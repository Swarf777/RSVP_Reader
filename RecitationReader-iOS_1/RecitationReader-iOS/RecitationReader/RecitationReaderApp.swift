import SwiftUI

@main
struct RecitationReaderApp: App {
    init() {
        SentenceFont.register()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
