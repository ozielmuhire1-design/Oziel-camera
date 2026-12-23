package com.oziel.camera

import android.os.CountDownTimer

class CaptureTimer {

    private var countDownTimer: CountDownTimer? = null

    var isRunning: Boolean = false
        private set

    fun start(
        seconds: Int,
        onTick: (Int) -> Unit,
        onCompleted: () -> Unit
    ) {
        cancel()

        if (seconds !in listOf(3, 5, 10)) {
            onCompleted()
            return
        }

        isRunning = true

        countDownTimer = object : CountDownTimer(
            seconds * 1000L,
            1000L
        ) {
            override fun onTick(millisUntilFinished: Long) {
                onTick(((millisUntilFinished + 999L) / 1000L).toInt())
            }

            override fun onFinish() {
                isRunning = false
                countDownTimer = null
                onCompleted()
            }
        }.start()
    }

    fun cancel() {
        countDownTimer?.cancel()
        countDownTimer = null
        isRunning = false
    }
}
