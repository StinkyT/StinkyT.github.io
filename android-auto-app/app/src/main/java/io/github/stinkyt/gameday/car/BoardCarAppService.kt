package io.github.stinkyt.gameday.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/** "Gameday Board": one screen with the followed game, the other games and the delay buttons. */
class BoardCarAppService : CarAppService() {
    // Sideload-only personal app: accept any Android Auto host.
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = BoardScreen(carContext)
    }
}
