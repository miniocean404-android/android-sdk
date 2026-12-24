package com.miniocean404.sdkdemo.debugkit

import android.os.Bundle
import android.widget.TextView
import androidx.activity.ComponentActivity

class SecondaryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            TextView(this).apply {
                id = android.R.id.text1
                text = "Secondary process"
            },
        )
    }
}
