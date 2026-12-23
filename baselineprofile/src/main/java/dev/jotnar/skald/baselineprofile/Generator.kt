package dev.jotnar.skald.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Arranque, Inicio y las tres bibliotecas, desplazando. No reproduce nada. */
@RunWith(AndroidJUnit4::class)
class Generator {
    @get:Rule val rule = BaselineProfileRule()

    @Test fun startupAndBrowsing() = rule.collect("dev.jotnar.skald", includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        Thread.sleep(3000)
        scroll()
        for (tab in listOf("Music", "Books", "Podcasts", "Home")) {
            // La barra de abajo (el último con ese texto; en Inicio hay filtros con el mismo nombre).
            device.findObjects(By.text(tab)).maxByOrNull { it.visibleBounds.top }?.click()
            Thread.sleep(1500)
            scroll()
        }
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.scroll() {
        val x = device.displayWidth / 2
        val h = device.displayHeight
        repeat(2) { device.swipe(x, h * 7 / 10, x, h * 3 / 10, 20); device.waitForIdle() }
        repeat(2) { device.swipe(x, h * 3 / 10, x, h * 7 / 10, 20); device.waitForIdle() }
    }
}
