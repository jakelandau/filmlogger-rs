import Foundation
import FilmLoggerFFI

/// One selectable group of home mediums, matching the Kotlin picker's
/// Disc / Tape / Digital & broadcast sections.
public struct HomeFormatGroup: Identifiable, Equatable {
    public let id: String
    public let label: String
    public let mediums: [HomeMediumOption]

    public init(id: String, label: String, mediums: [HomeMediumOption]) {
        self.id = id
        self.label = label
        self.mediums = mediums
    }
}

public extension FormatCatalog {
    /// The home-medium groups in catalog order with their mediums attached.
    var homeFormatGroups: [HomeFormatGroup] {
        mediumGroups.map { group in
            HomeFormatGroup(
                id: group.key,
                label: group.label,
                mediums: mediums.filter { $0.group == group.key }
            )
        }
    }

    /// The short log-card badge for a stored format, or `nil` when absent.
    func badgeLabel(for format: Format?) -> String? {
        FilmLoggerFFI.formatBadge(format: format)
    }
}

public extension Format {
    /// The short category badge shown before a log card's format summary.
    var badgeLabel: String? {
        FilmLoggerFFI.formatBadge(format: self)
    }
}
