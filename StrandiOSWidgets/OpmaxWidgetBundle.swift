import WidgetKit
import SwiftUI

/// The widget extension entry point. Bundles the glanceable widget, the live-HR Live Activity,
/// the heart-rate trace widget (#1957), the stress curve widget (#2040), the Lift Log session
/// Live Activity, and the strap-sync Live Activity.
@main
struct OpmaxWidgetBundle: WidgetBundle {
    var body: some Widget {
        OpmaxWidget()
        OpmaxLiveActivity()
        HeartRateWidget()
        StressWidget()
        LiftLiveActivity()
        SyncLiveActivity()
    }
}
