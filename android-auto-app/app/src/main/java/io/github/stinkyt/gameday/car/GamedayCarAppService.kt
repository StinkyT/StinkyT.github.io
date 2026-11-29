package io.github.stinkyt.gameday.car

import android.content.Intent
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.stinkyt.gameday.data.Prefs

class GamedayCarAppService : CarAppService() {
    // Sideload-only personal app: accept any Android Auto host.
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = GamedaySession()
}

class GamedaySession : Session() {
    val carSurface = CarSurface()

    override fun onCreateScreen(intent: Intent): Screen {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(carSurface)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
            }
        })

        val favorite = Prefs.favoriteTeam(carContext)
            ?: return GameListScreen(carContext, carSurface)
        // Open straight to the favorite team's scoreboard, with the game list underneath for "Games".
        carContext.getCarService(ScreenManager::class.java).push(GameListScreen(carContext, carSurface))
        return ScoreboardScreen(carContext, carSurface, ScoreboardScreen.Target.TeamGame(favorite))
    }
}
