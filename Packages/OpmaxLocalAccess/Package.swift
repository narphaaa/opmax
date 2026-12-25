// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "OpmaxLocalAccess",
    platforms: [.macOS(.v13)],
    products: [
        .library(name: "OpmaxLocalAccessCore", targets: ["OpmaxLocalAccessCore"]),
        .executable(name: "opmax-local-access", targets: ["opmax-local-access"]),
    ],
    dependencies: [
        // Supply-chain: pinned EXACT (not `from:`) so a clean resolve can't auto-pull a newer —
        // potentially compromised — upstream release. Must match the same exact version in the
        // other Packages/*/Package.swift and project.yml, or SPM resolution fails. Bump deliberately.
        .package(url: "https://github.com/groue/GRDB.swift.git", exact: "6.29.3"),
    ],
    targets: [
        .target(
            name: "OpmaxLocalAccessCore",
            dependencies: [
                .product(name: "GRDB", package: "GRDB.swift"),
            ]
        ),
        .executableTarget(
            name: "opmax-local-access",
            dependencies: ["OpmaxLocalAccessCore"]
        ),
        .testTarget(
            name: "OpmaxLocalAccessCoreTests",
            dependencies: [
                "OpmaxLocalAccessCore",
                .product(name: "GRDB", package: "GRDB.swift"),
            ]
        ),
    ]
)
