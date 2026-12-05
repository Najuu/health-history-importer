package com.example.shimport

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.shimport.ui.App
import com.example.shimport.ui.AppTheme
import com.example.shimport.ui.ImportViewModel

/** Imports Samsung Health and period calendar exports into Health Connect. */
class MainActivity : ComponentActivity() {
    private val vm: ImportViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { App(vm, onExit = ::finish) } }
    }
}
