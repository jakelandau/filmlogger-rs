import XCTest
@testable import FilmLoggerKit

final class FormatCatalogTests: XCTestCase {
    func testHomeMediumKeysRoundTripAndExposeBadges() throws {
        var parts = FormatParts(
            family: "dci",
            technology: "4k_laser",
            technologyCustom: "",
            screen: "plf",
            screenCustom: "",
            medium: "vhs",
            mediumCustom: "",
            threeD: false,
            hfr: false,
            dbox: false
        )

        let vhs = formatFromParts(parts: parts, venue: .home)
        XCTAssertEqual(vhs, .home(medium: .vhs, threeD: false, hfr: false))
        XCTAssertEqual(vhs.badgeLabel, "TAPE")
        XCTAssertEqual(formatParts(format: vhs, venue: .home).medium, "vhs")

        parts.medium = "umd"
        let umd = formatFromParts(parts: parts, venue: .home)
        XCTAssertEqual(umd, .home(medium: .umd, threeD: false, hfr: false))
        XCTAssertEqual(umd.badgeLabel, "DISC")

        parts.medium = "digital_purchase"
        let purchase = formatFromParts(parts: parts, venue: .home)
        XCTAssertEqual(
            purchase,
            .home(medium: .digitalPurchase, threeD: false, hfr: false)
        )
        XCTAssertEqual(purchase.badgeLabel, "DIGITAL")

        let filmID = try filmIdFromKey(key: "tmdb:550")
        XCTAssertEqual(filmKeyOf(filmId: filmID), "tmdb:550")
    }
}

final class FilmLoggerClientTests: XCTestCase {
    func testOpenEmptyLibraryAndExport() async throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("filmlogger-swift-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(
            at: directory,
            withIntermediateDirectories: true
        )
        defer { try? FileManager.default.removeItem(at: directory) }

        let client: FilmLoggerClient
        do {
            client = try await FilmLoggerClient.open(directory: directory)
        } catch {
            throw XCTSkip(
                "Core logger is unavailable in this build " +
                    "(for example no compiled TMDB key): \(error)"
            )
        }

        let catalog = await client.formatCatalog()
        XCTAssertEqual(
            catalog.homeFormatGroups.map(\.id),
            ["disc", "tape", "digital_broadcast"]
        )
        XCTAssertEqual(
            catalog.homeFormatGroups.first { $0.id == "disc" }?
                .mediums.first { $0.key == "umd" }?.label,
            "UMD"
        )
        XCTAssertEqual(
            catalog.badgeLabel(
                for: Format.home(medium: .vcd, threeD: false, hfr: false)
            ),
            "DISC"
        )

        let stats = try await client.stats()
        XCTAssertEqual(stats.totalViewings, 0)
        XCTAssertTrue(stats.viewingsByHomeGroup.isEmpty)

        let scopedStats = try await client.stats(scope: .year(year: 2026))
        XCTAssertEqual(scopedStats.totalViewings, 0)

        let settings = try await client.settings()
        XCTAssertEqual(settings.selectedBoard, "US")

        let logs = try await client.logs()
        XCTAssertTrue(logs.isEmpty)
        let films = try await client.films()
        XCTAssertTrue(films.isEmpty)
        let snapshot = try await client.snapshot()
        XCTAssertTrue(snapshot.logs.isEmpty)
        XCTAssertTrue(snapshot.films.isEmpty)
        XCTAssertEqual(snapshot.skippedLogs, 0)
        XCTAssertTrue(snapshot.ratingBoards.contains { $0.region == "US" })

        let exportPath = directory.appendingPathComponent("export.db").path
        try await client.exportDatabase(to: exportPath)
        XCTAssertTrue(FileManager.default.fileExists(atPath: exportPath))
    }
}
