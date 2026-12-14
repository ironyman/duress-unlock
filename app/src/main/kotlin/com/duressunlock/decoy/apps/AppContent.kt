package com.duressunlock.decoy.apps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.duressunlock.data.FakeData
import com.duressunlock.data.FakeRepo
import com.duressunlock.decoy.AppKind
import com.duressunlock.decoy.DecoyApp
import com.duressunlock.decoy.ImeScaffold

/** Renders a mock app inside its (animated) window. Nothing here launches a real app. */
@Composable
fun AppContent(app: DecoyApp, close: () -> Unit) {
    val s = app.samsung
    ImeScaffold(
        scope = "app",
        background = if (s) com.duressunlock.decoy.oneUiBg() else androidx.compose.material3.MaterialTheme.colorScheme.surface,
    ) {
        when (app.kind) {
            AppKind.PHONE -> PhoneApp(s)
            AppKind.MESSAGES -> MessagesApp(s)
            AppKind.CONTACTS -> ContactsApp(s)
            AppKind.CAMERA -> CameraApp()
            AppKind.GALLERY -> GalleryApp(s)
            AppKind.BROWSER -> BrowserApp()
            AppKind.EMAIL -> EmailApp(app.label)
            AppKind.CALENDAR -> CalendarApp()
            AppKind.CLOCK -> ClockApp(s)
            AppKind.CALCULATOR -> CalculatorApp()
            AppKind.SETTINGS -> SettingsApp(s)
            AppKind.NOTES -> NotesApp(app.label, s)
            AppKind.STUB -> StubApp(app)
        }
    }
}

@Composable
fun fakeData(): FakeData {
    val data by FakeRepo.state.collectAsState()
    return data
}
