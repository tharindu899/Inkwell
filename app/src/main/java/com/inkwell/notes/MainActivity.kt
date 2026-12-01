package com.inkwell.notes

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.inkwell.notes.auth.GoogleAuth
import com.inkwell.notes.reminder.Reminders
import com.inkwell.notes.ui.nav.InkwellApp

class MainActivity : FragmentActivity() {
    private lateinit var auth: GoogleAuth

    /** Note to open because a reminder notification was tapped. */
    private var openNote by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        auth = GoogleAuth(this)
        openNote = intent?.getStringExtra(Reminders.EXTRA_OPEN)
        // Only the first start with this intent counts, not a re-creation (rotation ...).
        intent?.removeExtra(Reminders.EXTRA_OPEN)
        setContent { InkwellApp(auth, openNote = openNote, onOpenNoteHandled = { openNote = null }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(Reminders.EXTRA_OPEN)?.let { openNote = it }
        intent.removeExtra(Reminders.EXTRA_OPEN)
    }
}
