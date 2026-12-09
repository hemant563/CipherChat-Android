package com.example.cipherchat.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.cipherchat.data.webrtc.WebRtcManager
import org.webrtc.SurfaceViewRenderer

class CallOverlayViewModel(application: Application) : AndroidViewModel(application) {

    val webRtcManager = WebRtcManager(application)

    val callState = webRtcManager.callState
    val isMuted = webRtcManager.isMuted
    val isCameraOff = webRtcManager.isCameraOff
    val isSpeakerOn = webRtcManager.isSpeakerOn

    fun initSurfaceViews(local: SurfaceViewRenderer, remote: SurfaceViewRenderer) {
        webRtcManager.initSurfaceViews(local, remote)
    }

    fun initiateCall(targetUserId: String, targetName: String, targetAvatar: String?, callType: String) {
        webRtcManager.initiateCall(targetUserId, targetName, targetAvatar, callType)
    }

    fun acceptCall() {
        webRtcManager.acceptCall()
    }

    fun rejectCall() {
        webRtcManager.rejectCall()
    }

    fun endCall() {
        webRtcManager.endCall()
    }

    fun toggleMute() {
        webRtcManager.toggleMute()
    }

    fun toggleCamera() {
        webRtcManager.toggleCamera()
    }

    fun toggleSpeaker() {
        webRtcManager.toggleSpeaker()
    }

    fun switchCamera() {
        webRtcManager.switchCamera()
    }
}
