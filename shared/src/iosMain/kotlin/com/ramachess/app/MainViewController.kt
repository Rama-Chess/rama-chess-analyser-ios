package com.ramachess.app

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** The view controller the Swift app shows: `MainViewControllerKt.MainViewController()`. */
fun MainViewController(): UIViewController = ComposeUIViewController { AnalyserAppRoot() }
