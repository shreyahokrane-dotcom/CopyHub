package com.example.universalcopy

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

class ProcessTextActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val selectedText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        val room = getSharedPreferences("copy_bloom", Context.MODE_PRIVATE)
            .getString("room_code", "").orEmpty()

        if (selectedText.isNotBlank() && room.isNotBlank()) {
            ClipboardUploadWorker.enqueue(applicationContext, room, selectedText)
            Toast.makeText(this, "Sending to Universal Copy", Toast.LENGTH_SHORT).show()
        } else if (selectedText.isNotBlank()) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, selectedText)
            )
        }

        setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, selectedText))
        finish()
    }
}
