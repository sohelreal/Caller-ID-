package com.example.callerid.service

import android.content.Context
import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.example.callerid.cache.CallerLookupRepository
import com.example.callerid.cache.ResolvedCallerProfile
import com.example.callerid.ui.InCallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object CallManager {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var inCallService: InCallService? = null

    private val _currentCall = MutableStateFlow<Call?>(null)
    val currentCall = _currentCall.asStateFlow()

    private val _callState = MutableStateFlow(Call.STATE_DISCONNECTED)
    val callState = _callState.asStateFlow()

    private val _callerProfile = MutableStateFlow<ResolvedCallerProfile?>(null)
    val callerProfile = _callerProfile.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn = _isSpeakerOn.asStateFlow()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            _callState.value = state
            if (state == Call.STATE_DISCONNECTED) {
                _currentCall.value = null
                _callerProfile.value = null
                _isMuted.value = false
                _isSpeakerOn.value = false
            }
        }
    }

    fun attachService(service: InCallService?) {
        inCallService = service
        @Suppress("DEPRECATION")
        service?.callAudioState?.let { updateAudioState(it) }
    }

    @Suppress("DEPRECATION")
    fun updateAudioState(audioState: CallAudioState) {
        _isMuted.value = audioState.isMuted
        _isSpeakerOn.value = audioState.route == CallAudioState.ROUTE_SPEAKER
    }

    fun setCall(context: Context, call: Call?) {
        _currentCall.value?.unregisterCallback(callCallback)
        _currentCall.value = call

        if (call == null) {
            _callState.value = Call.STATE_DISCONNECTED
            _callerProfile.value = null
            return
        }

        _callState.value = call.state
        call.registerCallback(callCallback)

        val rawNumber = call.details?.handle?.schemeSpecificPart.orEmpty()
        scope.launch {
            val profile = CallerLookupRepository(context).resolveCaller(rawNumber)
            _callerProfile.value = profile
        }
    }

    fun answer() {
        _currentCall.value?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun hangUp() {
        val call = _currentCall.value ?: return
        if (call.state == Call.STATE_RINGING) {
            call.reject(false, null)
        } else {
            call.disconnect()
        }
    }

    fun toggleMute() {
        val nextMute = !_isMuted.value
        inCallService?.setMuted(nextMute)
        _isMuted.value = nextMute
    }

    fun toggleSpeaker() {
        val nextSpeaker = !_isSpeakerOn.value
        @Suppress("DEPRECATION")
        val route = if (nextSpeaker) {
            CallAudioState.ROUTE_SPEAKER
        } else {
            CallAudioState.ROUTE_EARPIECE
        }
        @Suppress("DEPRECATION")
        inCallService?.setAudioRoute(route)
        _isSpeakerOn.value = nextSpeaker
    }
}

class CustomInCallService : InCallService() {

    override fun onCreate() {
        super.onCreate()
        CallManager.attachService(this)
    }

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        CallManager.updateAudioState(audioState)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.attachService(this)
        CallManager.setCall(applicationContext, call)

        val intent = Intent(this, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.setCall(applicationContext, null)
    }

    override fun onDestroy() {
        CallManager.attachService(null)
        super.onDestroy()
    }
}
