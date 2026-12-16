package com.quackback.example
import android.app.Application
import android.util.Log
import com.quackback.sdk.*

class ExampleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Quackback.configure(this, QuackbackConfig(instanceUrl = "http://10.0.2.2:3000"))
        // Visitors start anonymous. To identify a signed-in user, fetch a token
        // signed by your backend and call Quackback.identify(ssoToken = token).
        Quackback.on(QuackbackEvent.IDENTIFY) { Log.i("Quackback", "identify: $it") }
        Quackback.on(QuackbackEvent.VOTE) { Log.i("Quackback", "vote: $it") }
        Quackback.on(QuackbackEvent.POST_CREATED) { Log.i("Quackback", "post created: $it") }
    }
}
