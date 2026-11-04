package com.example.splitwise

import androidx.compose.ui.window.ComposeUIViewController
import com.example.splitwise.spike.SpikeApp

/** iosApp's root view controller (iosApp/iosApp/ContentView.swift). Phase 0 shows the spike; Phase 5 the real app. */
fun MainViewController() = ComposeUIViewController { SpikeApp() }
