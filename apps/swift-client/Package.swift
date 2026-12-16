// swift-tools-version: 5.9

import PackageDescription

let package = Package(
    name: "FilmLoggerKit",
    platforms: [
        .macOS(.v13),
        .iOS(.v16),
    ],
    products: [
        .library(name: "FilmLoggerKit", targets: ["FilmLoggerKit"]),
    ],
    targets: [
        // Generated UniFFI C header lands in Sources/filmlogger_rs_ffiFFI/include.
        .target(
            name: "filmlogger_rs_ffiFFI",
            path: "Sources/filmlogger_rs_ffiFFI",
            sources: ["empty.c"],
            publicHeadersPath: "include"
        ),
        // Generated UniFFI Swift bindings land in Sources/FilmLoggerFFI.
        .target(
            name: "FilmLoggerFFI",
            dependencies: ["filmlogger_rs_ffiFFI"],
            path: "Sources/FilmLoggerFFI"
        ),
        .target(
            name: "FilmLoggerKit",
            dependencies: ["FilmLoggerFFI"],
            path: "Sources/FilmLoggerKit",
            linkerSettings: [.linkedLibrary("filmlogger_rs_ffi")]
        ),
        .testTarget(
            name: "FilmLoggerKitTests",
            dependencies: ["FilmLoggerKit"],
            path: "Tests/FilmLoggerKitTests"
        ),
    ]
)
