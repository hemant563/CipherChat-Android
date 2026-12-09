package com.example.cipherchat.data.webrtc

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.example.cipherchat.data.firebase.FirebaseRepository
import com.example.cipherchat.utils.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.webrtc.*
import java.util.UUID

sealed class CallState {
    object Idle : CallState()
    data class RingingIncoming(
        val callId: String,
        val callerId: String,
        val callerName: String,
        val callerAvatar: String?,
        val callType: String,
        val sdpOffer: String
    ) : CallState()
    data class CallingOutgoing(
        val callId: String,
        val targetUserId: String,
        val targetName: String,
        val targetAvatar: String?,
        val callType: String
    ) : CallState()
    data class Connected(
        val callId: String,
        val targetUserId: String,
        val targetName: String,
        val targetAvatar: String?,
        val callType: String
    ) : CallState()
    data class Ended(val reason: String = "Call ended") : CallState()
}

class WebRtcManager(private val context: Context) {

    private val TAG = "WebRtcManager"
    private val scope = CoroutineScope(Dispatchers.Main)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val firebaseRepo = FirebaseRepository

    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null

    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var rootEglBase: EglBase? = null

    private var callUpdatesJob: Job? = null
    private var candidatesJob: Job? = null

    private val _callState = MutableStateFlow<CallState>(CallState.Idle)
    val callState: StateFlow<CallState> = _callState.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isCameraOff = MutableStateFlow(false)
    val isCameraOff: StateFlow<Boolean> = _isCameraOff.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(true)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    var localSurfaceView: SurfaceViewRenderer? = null
    var remoteSurfaceView: SurfaceViewRenderer? = null

    init {
        initPeerConnectionFactory()
        listenIncomingFirebaseCalls()
    }

    private fun initPeerConnectionFactory() {
        try {
            rootEglBase = EglBase.create()

            val initializationOptions = PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(true)
                .createInitializationOptions()
            PeerConnectionFactory.initialize(initializationOptions)

            val options = PeerConnectionFactory.Options()
            val encoderFactory = DefaultVideoEncoderFactory(rootEglBase?.eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(rootEglBase?.eglBaseContext)

            peerConnectionFactory = PeerConnectionFactory.builder()
                .setOptions(options)
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize WebRTC PeerConnectionFactory", e)
        }
    }

    fun initSurfaceViews(local: SurfaceViewRenderer, remote: SurfaceViewRenderer) {
        val eglContext = rootEglBase?.eglBaseContext ?: return

        if (localSurfaceView != local) {
            try {
                localSurfaceView?.release()
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing old local surface view", e)
            }
            localSurfaceView = local.apply {
                try {
                    init(eglContext, null)
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "Local surface view already initialized", e)
                }
                setEnableHardwareScaler(true)
                setMirror(true)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            }
        }

        localVideoTrack?.let { track ->
            try {
                track.removeSink(localSurfaceView)
            } catch (e: Exception) {}
            localSurfaceView?.let { track.addSink(it) }
        }

        if (remoteSurfaceView != remote) {
            try {
                remoteSurfaceView?.release()
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing old remote surface view", e)
            }
            remoteSurfaceView = remote.apply {
                try {
                    init(eglContext, null)
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "Remote surface view already initialized", e)
                }
                setEnableHardwareScaler(true)
                setMirror(false)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            }
        }

        remoteVideoTrack?.let { track ->
            try {
                track.removeSink(remoteSurfaceView)
            } catch (e: Exception) {}
            remoteSurfaceView?.let { track.addSink(it) }
        }
    }

    private fun listenIncomingFirebaseCalls() {
        scope.launch {
            firebaseRepo.listenIncomingCalls().collect { data ->
                if (data.isNotEmpty() && _callState.value is CallState.Idle) {
                    val callId = data["callId"]?.toString() ?: return@collect
                    val callerId = data["callerId"]?.toString() ?: ""
                    val callerName = data["callerName"]?.toString() ?: "Cipher User"
                    val callerAvatar = data["callerAvatar"]?.toString()
                    val callType = data["callType"]?.toString() ?: "audio"
                    val sdpOffer = data["sdpOffer"]?.toString() ?: ""

                    if (sdpOffer.isNotBlank()) {
                        NotificationHelper.notifyIncomingCall(context, callId, callerName, callType)
                        _callState.value = CallState.RingingIncoming(
                            callId = callId,
                            callerId = callerId,
                            callerName = callerName,
                            callerAvatar = callerAvatar,
                            callType = callType,
                            sdpOffer = sdpOffer
                        )
                        listenCallSignaling(callId)
                    }
                }
            }
        }
    }

    fun initiateCall(targetUserId: String, targetName: String, targetAvatar: String?, callType: String) {
        val callId = UUID.randomUUID().toString()
        _callState.value = CallState.CallingOutgoing(callId, targetUserId, targetName, targetAvatar, callType)

        createPeerConnection(targetUserId, callId)
        startLocalMedia(callType == "video")
        listenCallSignaling(callId)

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (callType == "video") "true" else "false"))
        }

        peerConnection?.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                sdp ?: return
                peerConnection?.setLocalDescription(SimpleSdpObserver(), sdp)
                scope.launch {
                    val callerProfile = firebaseRepo.getCurrentUserProfile()
                    firebaseRepo.createCallSignal(
                        callId = callId,
                        targetUserId = targetUserId,
                        callerName = callerProfile?.getEffectiveName() ?: "Cipher User",
                        callerAvatar = callerProfile?.avatar,
                        callType = callType,
                        sdpOffer = sdp.description
                    )
                }
            }
        }, constraints)
    }

    fun acceptCall() {
        NotificationHelper.stopRingtone()
        val state = _callState.value as? CallState.RingingIncoming ?: return
        _callState.value = CallState.Connected(
            callId = state.callId,
            targetUserId = state.callerId,
            targetName = state.callerName,
            targetAvatar = state.callerAvatar,
            callType = state.callType
        )

        createPeerConnection(state.callerId, state.callId)
        startLocalMedia(state.callType == "video")

        val offerSdp = SessionDescription(SessionDescription.Type.OFFER, state.sdpOffer)
        peerConnection?.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (state.callType == "video") "true" else "false"))
                }
                peerConnection?.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(sdp: SessionDescription?) {
                        sdp ?: return
                        peerConnection?.setLocalDescription(SimpleSdpObserver(), sdp)
                        scope.launch {
                            firebaseRepo.answerCallSignal(state.callId, sdp.description)
                        }
                    }
                }, constraints)
            }
        }, offerSdp)
    }

    fun rejectCall() {
        val state = _callState.value as? CallState.RingingIncoming ?: return
        scope.launch {
            firebaseRepo.updateCallStatus(state.callId, "rejected")
        }
        endCall("Call rejected")
    }

    fun endCall(reason: String = "Call ended") {
        val state = _callState.value
        val callId = when (state) {
            is CallState.Connected -> state.callId
            is CallState.CallingOutgoing -> state.callId
            is CallState.RingingIncoming -> state.callId
            else -> null
        }

        if (callId != null) {
            scope.launch {
                firebaseRepo.updateCallStatus(callId, "ended")
            }
        }

        cleanup()
        _callState.value = CallState.Ended(reason)
        scope.launch {
            kotlinx.coroutines.delay(1000)
            _callState.value = CallState.Idle
        }
    }

    private fun listenCallSignaling(callId: String) {
        callUpdatesJob?.cancel()
        callUpdatesJob = scope.launch {
            firebaseRepo.listenCallUpdates(callId).collect { data ->
                val status = data["status"]?.toString() ?: ""
                val sdpAnswer = data["sdpAnswer"]?.toString()

                if (status == "connected" && !sdpAnswer.isNullOrBlank() && _callState.value is CallState.CallingOutgoing) {
                    val current = _callState.value as CallState.CallingOutgoing
                    val sessionDescription = SessionDescription(SessionDescription.Type.ANSWER, sdpAnswer)
                    peerConnection?.setRemoteDescription(SimpleSdpObserver(), sessionDescription)
                    _callState.value = CallState.Connected(
                        callId = current.callId,
                        targetUserId = current.targetUserId,
                        targetName = current.targetName,
                        targetAvatar = current.targetAvatar,
                        callType = current.callType
                    )
                } else if (status == "rejected") {
                    endCall("Call rejected")
                } else if (status == "ended") {
                    endCall("Call ended")
                }
            }
        }

        candidatesJob?.cancel()
        candidatesJob = scope.launch {
            firebaseRepo.listenCallCandidates(callId).collect { candidates ->
                for (candMap in candidates) {
                    val sdpMid = candMap["sdpMid"]?.toString() ?: ""
                    val sdpMLineIndex = (candMap["sdpMLineIndex"] as? Long)?.toInt() ?: 0
                    val candidateStr = candMap["candidate"]?.toString() ?: ""

                    if (candidateStr.isNotBlank()) {
                        val iceCandidate = IceCandidate(sdpMid, sdpMLineIndex, candidateStr)
                        peerConnection?.addIceCandidate(iceCandidate)
                    }
                }
            }
        }
    }

    private fun createPeerConnection(targetUserId: String, callId: String) {
        val rtcConfig = PeerConnection.RTCConfiguration(
            listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        ).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        peerConnection = peerConnectionFactory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate ?: return
                scope.launch {
                    val candidateMap = mapOf(
                        "sdpMid" to candidate.sdpMid,
                        "sdpMLineIndex" to candidate.sdpMLineIndex,
                        "candidate" to candidate.sdp
                    )
                    firebaseRepo.addIceCandidateSignal(callId, candidateMap)
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

            override fun onAddStream(stream: MediaStream?) {
                stream?.videoTracks?.firstOrNull()?.let { track ->
                    remoteVideoTrack = track
                    remoteSurfaceView?.let { view ->
                        try {
                            track.removeSink(view)
                        } catch (_: Exception) {}
                        track.addSink(view)
                    }
                }
            }

            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                if (receiver?.track() is VideoTrack) {
                    val track = receiver.track() as VideoTrack
                    remoteVideoTrack = track
                    remoteSurfaceView?.let { view ->
                        try {
                            track.removeSink(view)
                        } catch (_: Exception) {}
                        track.addSink(view)
                    }
                }
            }
        })
    }

    private fun startLocalMedia(enableVideo: Boolean) {
        val factory = peerConnectionFactory ?: return

        // Audio Track
        val audioSource = factory.createAudioSource(MediaConstraints())
        localAudioTrack = factory.createAudioTrack("ARDAMSa0", audioSource)
        peerConnection?.addTrack(localAudioTrack, listOf("ARDAMS"))

        // Video Track
        if (enableVideo) {
            val capturer = createCameraCapturer()
            if (capturer != null) {
                videoCapturer = capturer
                val videoSource = factory.createVideoSource(capturer.isScreencast)
                val surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", rootEglBase?.eglBaseContext)
                capturer.initialize(surfaceTextureHelper, context, videoSource.capturerObserver)
                capturer.startCapture(1280, 720, 30)

                localVideoTrack = factory.createVideoTrack("ARDAMSv0", videoSource)
                localSurfaceView?.let { localVideoTrack?.addSink(it) }
                peerConnection?.addTrack(localVideoTrack, listOf("ARDAMS"))
            }
        }

        setSpeakerphoneOn(true)
    }

    private fun createCameraCapturer(): VideoCapturer? {
        val enumerator = Camera2Enumerator(context)
        val deviceNames = enumerator.deviceNames

        // Prefer front camera
        for (deviceName in deviceNames) {
            if (enumerator.isFrontFacing(deviceName)) {
                return enumerator.createCapturer(deviceName, null)
            }
        }
        // Fallback to back camera
        for (deviceName in deviceNames) {
            if (enumerator.isBackFacing(deviceName)) {
                return enumerator.createCapturer(deviceName, null)
            }
        }
        return null
    }

    fun toggleMute(): Boolean {
        val newMuted = !_isMuted.value
        _isMuted.value = newMuted
        localAudioTrack?.setEnabled(!newMuted)
        return newMuted
    }

    fun toggleCamera(): Boolean {
        val newCameraOff = !_isCameraOff.value
        _isCameraOff.value = newCameraOff
        localVideoTrack?.setEnabled(!newCameraOff)
        return newCameraOff
    }

    fun toggleSpeaker(): Boolean {
        val newSpeaker = !_isSpeakerOn.value
        _isSpeakerOn.value = newSpeaker
        setSpeakerphoneOn(newSpeaker)
        return newSpeaker
    }

    private fun setSpeakerphoneOn(on: Boolean) {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isSpeakerphoneOn = on
    }

    fun switchCamera() {
        (videoCapturer as? CameraVideoCapturer)?.switchCamera(null)
    }

    private fun cleanup() {
        try {
            NotificationHelper.stopRingtone()
            callUpdatesJob?.cancel()
            candidatesJob?.cancel()

            videoCapturer?.stopCapture()
            videoCapturer?.dispose()
            videoCapturer = null

            localVideoTrack?.dispose()
            localVideoTrack = null

            remoteVideoTrack?.dispose()
            remoteVideoTrack = null

            localAudioTrack?.dispose()
            localAudioTrack = null

            try {
                localSurfaceView?.release()
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing local surface view", e)
            }
            localSurfaceView = null

            try {
                remoteSurfaceView?.release()
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing remote surface view", e)
            }
            remoteSurfaceView = null

            peerConnection?.close()
            peerConnection = null

            audioManager.mode = AudioManager.MODE_NORMAL
        } catch (e: Exception) {
            Log.e(TAG, "Error cleaning up WebRTC resources", e)
        }
    }

    open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(reason: String?) {}
        override fun onSetFailure(reason: String?) {}
    }
}
