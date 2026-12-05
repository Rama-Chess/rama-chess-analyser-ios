import SwiftUI
import os
import UIKit
import Shared

// Rama Chess Analyser: the whole app is the shared Compose UI; Swift only hosts it and links the engines.
//
// SwiftUI names are written in full (SwiftUI.App, UIViewControllerRepresentableContext) on purpose:
// the Shared framework exports look-alikes of Android classes such as `Context`.
struct ComposeView: UIViewControllerRepresentable {
    typealias UIViewControllerType = UIViewController

    func makeUIViewController(
        context: UIViewControllerRepresentableContext<ComposeView>
    ) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(
        _ uiViewController: UIViewController,
        context: UIViewControllerRepresentableContext<ComposeView>
    ) {}
}

/// The chess engines inside the app (engine/rc_engine.cpp): Stockfish 19 first, more engines later.
final class LinkedEngine: NSObject, IosEngine {
    func start(engine: String) -> Int64 { Int64(rc_engine_start(engine)) }
    func writeLine(session: Int64, line: String) { rc_engine_write_line(Int(session), line) }
    func readLine(session: Int64) -> String? {
        guard let p = rc_engine_read_line(Int(session)) else { return nil }
        return String(cString: p)
    }
    func stop(session: Int64) { rc_engine_stop(Int(session)) }
    func availableMemoryMb() -> Int64 { Int64(os_proc_available_memory() / 1_048_576) }
}

@main
struct iOSApp: SwiftUI.App {
    private let store = ProStore()

    init() {
        // before the first screen, so the first analysis finds the engine
        IosEngineBridge.shared.engine = LinkedEngine()
        // Pro (Rs 199 a month) through the App Store; no login - the Apple ID is the account
        IosStoreBridge.shared.install(store: store)
        store.start()
        // CI screenshots: `simctl launch ... -openMenu YES` shows the side menu
        if UserDefaults.standard.bool(forKey: "openMenu") { SideMenuState.shared.isOpen = true }
    }

    var body: some SwiftUI.Scene {
        SwiftUI.WindowGroup {
            ComposeView()
                .ignoresSafeArea()
        }
    }
}
