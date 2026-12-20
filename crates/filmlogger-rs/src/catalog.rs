//! The viewing-format catalog: the single source of truth for the format
//! hierarchy, its labels, and which projection × technology × auditorium
//! combinations are legal.
//!
//! Both apps render their format pickers from [`format_catalog`], so labels
//! and legality rules cannot drift between the Rust validation, the desktop
//! UI, and the Android UI.

use std::collections::BTreeMap;

use serde::Serialize;

use crate::domain::{Dci, Film, Flag, Format, HomeMedium, Imax, Projection, ScreenClass};

/// A selectable catalog entry: a stable key and its display label.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct FormatOption {
    /// The key used in a serialized [`Format`] (and as the enum's serde tag).
    pub key: String,
    /// The human-readable label.
    pub label: String,
}

impl FormatOption {
    fn new(key: &str, label: &str) -> Self {
        Self {
            key: key.to_owned(),
            label: label.to_owned(),
        }
    }
}

/// One built-in home release medium and its catalog group.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct HomeMediumOption {
    /// The stable medium key.
    pub key: String,
    /// The human-readable label.
    pub label: String,
    /// The selection group key from [`FormatCatalog::medium_groups`].
    pub group: String,
}

/// One legal projection × technology × auditorium combination.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct FormatLegality {
    /// The projection family: `dci`, `imax`, or `film`.
    pub family: String,
    /// The technology key.
    pub technology: String,
    /// The auditorium key.
    pub screen: String,
    /// The flags this combination may carry.
    pub allowed_flags: Vec<String>,
    /// The flags this combination must carry (theatre screens force none).
    pub forced_flags: Vec<String>,
}

/// Flag rules for one home release medium.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct HomeFormatLegality {
    /// The release-medium key.
    pub medium: String,
    /// The flags this medium may carry.
    pub allowed_flags: Vec<String>,
    /// The flags this medium must carry.
    pub forced_flags: Vec<String>,
}

/// The whole format catalog.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct FormatCatalog {
    /// The projection families, in display order.
    pub families: Vec<FormatOption>,
    /// The technologies per family key.
    pub technologies: BTreeMap<String, Vec<FormatOption>>,
    /// The auditoria legal for each family key.
    pub screens: BTreeMap<String, Vec<FormatOption>>,
    /// The home release mediums, with their selection group.
    pub mediums: Vec<HomeMediumOption>,
    /// The home selection groups, in display order.
    pub medium_groups: Vec<FormatOption>,
    /// The presentation flags.
    pub flag_labels: Vec<FormatOption>,
    /// Every legal projection × technology × auditorium combination.
    pub legal: Vec<FormatLegality>,
    /// Flag rules for each home release medium.
    pub home_legal: Vec<HomeFormatLegality>,
}

/// The format keys of the presentation flags, in display order.
const FLAG_KEYS: [(&str, Flag); 3] = [
    ("three_d", Flag::ThreeD),
    ("hfr", Flag::Hfr),
    ("dbox", Flag::Dbox),
];

impl Dci {
    /// The catalog key for this technology.
    #[must_use]
    pub fn key(&self) -> &str {
        match self {
            Dci::Lamp2K => "2k_lamp",
            Dci::Laser2K => "2k_laser",
            Dci::Lamp4K => "4k_lamp",
            Dci::Laser4K => "4k_laser",
            Dci::Custom(id) => id,
        }
    }
}

impl Imax {
    /// The catalog key for this technology.
    #[must_use]
    pub fn key(&self) -> &str {
        match self {
            Imax::Xenon2K => "2k_xenon",
            Imax::Laser4KSingle => "4k_single_laser",
            Imax::Laser4KDual => "4k_dual_laser",
            Imax::Film70mm => "70mm",
            Imax::Custom(id) => id,
        }
    }
}

impl Film {
    /// The catalog key for this technology.
    #[must_use]
    pub fn key(&self) -> &str {
        match self {
            Film::Mm16 => "16mm",
            Film::Mm35 => "35mm",
            Film::Mm70 => "70mm",
            Film::Custom(id) => id,
        }
    }
}

impl ScreenClass {
    /// The catalog key for this auditorium class.
    #[must_use]
    pub fn key(&self) -> &str {
        match self {
            ScreenClass::Regular => "regular",
            ScreenClass::Plf => "plf",
            ScreenClass::Vip => "vip",
            ScreenClass::FourDx => "4dx",
            ScreenClass::ScreenX => "screenx",
            ScreenClass::ImaxClassic => "imax_class",
            ScreenClass::ImaxRetrofit => "imax_retrofit",
            ScreenClass::Ultra4Dx => "ultra_4dx",
            ScreenClass::Custom(id) => id,
        }
    }
}

impl HomeMedium {
    /// The catalog key for this release medium.
    #[must_use]
    pub fn key(&self) -> &str {
        match self {
            HomeMedium::Dvd => "dvd",
            HomeMedium::HdDvd => "hd_dvd",
            HomeMedium::BluRay => "bluray",
            HomeMedium::BluRay3D => "bluray_3d",
            HomeMedium::UhdBluRay => "uhd_bluray",
            HomeMedium::LaserDisc => "laserdisc",
            HomeMedium::Vcd => "vcd",
            HomeMedium::Umd => "umd",
            HomeMedium::Vhs => "vhs",
            HomeMedium::Betamax => "betamax",
            HomeMedium::DTheatre => "d_theatre",
            HomeMedium::Streaming => "streaming",
            HomeMedium::DigitalPurchase => "digital_purchase",
            HomeMedium::Broadcast => "broadcast",
            HomeMedium::Telecine => "telecine",
            HomeMedium::Custom(id) => id,
        }
    }

    /// The selection group key for this medium. Custom values use `"other"`.
    #[must_use]
    pub fn group_key(&self) -> &'static str {
        match self {
            HomeMedium::Dvd
            | HomeMedium::HdDvd
            | HomeMedium::BluRay
            | HomeMedium::BluRay3D
            | HomeMedium::UhdBluRay
            | HomeMedium::LaserDisc
            | HomeMedium::Vcd
            | HomeMedium::Umd => "disc",
            HomeMedium::Vhs | HomeMedium::Betamax | HomeMedium::DTheatre => "tape",
            HomeMedium::Streaming
            | HomeMedium::DigitalPurchase
            | HomeMedium::Broadcast
            | HomeMedium::Telecine => "digital_broadcast",
            HomeMedium::Custom(_) => "other",
        }
    }
}

/// The home selection groups, in display order.
const HOME_GROUPS: [(&str, &str); 3] = [
    ("disc", "Disc"),
    ("tape", "Tape"),
    ("digital_broadcast", "Digital & broadcast"),
];

impl Projection {
    /// The family key: `dci`, `imax`, or `film`.
    #[must_use]
    pub fn family_key(&self) -> &'static str {
        match self {
            Projection::Dci(_) => "dci",
            Projection::Imax(_) => "imax",
            Projection::Film(_) => "film",
        }
    }

    /// The technology key within the family.
    #[must_use]
    pub fn tech_key(&self) -> &str {
        match self {
            Projection::Dci(dci) => dci.key(),
            Projection::Imax(imax) => imax.key(),
            Projection::Film(film) => film.key(),
        }
    }
}

/// The family labels, in display order.
const FAMILY_LABELS: [(&str, &str); 3] =
    [("dci", "Digital (DCI)"), ("imax", "IMAX"), ("film", "Film")];

/// The DCI technology options.
fn dci_options() -> Vec<FormatOption> {
    vec![
        FormatOption::new("2k_lamp", "2K xenon"),
        FormatOption::new("2k_laser", "2K laser"),
        FormatOption::new("4k_lamp", "4K xenon"),
        FormatOption::new("4k_laser", "4K laser"),
    ]
}

/// The IMAX technology options.
fn imax_options() -> Vec<FormatOption> {
    vec![
        FormatOption::new("2k_xenon", "2K xenon"),
        FormatOption::new("4k_single_laser", "4K single laser"),
        FormatOption::new("4k_dual_laser", "4K dual laser"),
        FormatOption::new("70mm", "70mm"),
    ]
}

/// The film technology options.
fn film_options() -> Vec<FormatOption> {
    vec![
        FormatOption::new("16mm", "16mm"),
        FormatOption::new("35mm", "35mm"),
        FormatOption::new("70mm", "70mm"),
    ]
}

/// Every auditorium class, in display order.
fn all_screens() -> Vec<(ScreenClass, &'static str)> {
    vec![
        (ScreenClass::Regular, "Regular"),
        (ScreenClass::Plf, "PLF"),
        (ScreenClass::Vip, "VIP"),
        (ScreenClass::FourDx, "4DX"),
        (ScreenClass::ScreenX, "ScreenX"),
        (ScreenClass::ImaxClassic, "1.43:1"),
        (ScreenClass::ImaxRetrofit, "1.90:1"),
        (ScreenClass::Ultra4Dx, "Ultra 4DX"),
    ]
}

/// A representative projection for a family, used to filter its auditoria
/// (every technology in a family runs on the same screens).
fn representative(family: &str) -> Projection {
    match family {
        "imax" => Projection::Imax(Imax::Laser4KDual),
        "film" => Projection::Film(Film::Mm35),
        _ => Projection::Dci(Dci::Laser4K),
    }
}

/// The technologies of a family as concrete projections.
fn technologies(family: &str) -> Vec<Projection> {
    match family {
        "imax" => vec![
            Projection::Imax(Imax::Xenon2K),
            Projection::Imax(Imax::Laser4KSingle),
            Projection::Imax(Imax::Laser4KDual),
            Projection::Imax(Imax::Film70mm),
        ],
        "film" => vec![
            Projection::Film(Film::Mm16),
            Projection::Film(Film::Mm35),
            Projection::Film(Film::Mm70),
        ],
        _ => vec![
            Projection::Dci(Dci::Lamp2K),
            Projection::Dci(Dci::Laser2K),
            Projection::Dci(Dci::Lamp4K),
            Projection::Dci(Dci::Laser4K),
        ],
    }
}

/// The technology options of a family.
fn technology_options(family: &str) -> Vec<FormatOption> {
    match family {
        "imax" => imax_options(),
        "film" => film_options(),
        _ => dci_options(),
    }
}

/// The auditoria a family's projections can run in.
fn family_screens(family: &str) -> Vec<(ScreenClass, &'static str)> {
    let projection = representative(family);
    all_screens()
        .into_iter()
        .filter(|(screen, _)| projection.runs_on(screen))
        .collect()
}

/// The presentation-flag keys allowed for a projection and auditorium.
fn allowed_flags(projection: &Projection, screen: &ScreenClass) -> Vec<String> {
    FLAG_KEYS
        .iter()
        .filter(|(_, flag)| projection.allows(*flag) && screen.allows(*flag))
        .map(|(key, _)| (*key).to_owned())
        .collect()
}

/// The whole format catalog, built from the non-custom variants.
#[must_use]
pub fn format_catalog() -> FormatCatalog {
    let mut technologies_map = BTreeMap::new();
    let mut screens_map = BTreeMap::new();
    let mut legal = Vec::new();
    for (family, _) in FAMILY_LABELS {
        technologies_map.insert(family.to_owned(), technology_options(family));
        screens_map.insert(
            family.to_owned(),
            family_screens(family)
                .into_iter()
                .map(|(screen, label)| FormatOption::new(screen.key(), label))
                .collect(),
        );
        for projection in technologies(family) {
            for (screen, _) in family_screens(family) {
                legal.push(FormatLegality {
                    family: family.to_owned(),
                    technology: projection.tech_key().to_owned(),
                    screen: screen.key().to_owned(),
                    allowed_flags: allowed_flags(&projection, &screen),
                    forced_flags: Vec::new(),
                });
            }
        }
    }
    FormatCatalog {
        families: FAMILY_LABELS
            .iter()
            .map(|(key, label)| FormatOption::new(key, label))
            .collect(),
        technologies: technologies_map,
        screens: screens_map,
        mediums: home_mediums()
            .iter()
            .map(|medium| HomeMediumOption {
                key: medium.key().to_owned(),
                label: medium_label(medium),
                group: medium.group_key().to_owned(),
            })
            .collect(),
        medium_groups: HOME_GROUPS
            .iter()
            .map(|(key, label)| FormatOption::new(key, label))
            .collect(),
        flag_labels: vec![
            FormatOption::new("three_d", "3D"),
            FormatOption::new("hfr", "HFR"),
            FormatOption::new("dbox", "D-BOX"),
        ],
        legal,
        home_legal: home_legal(),
    }
}

/// The built-in home release mediums, in display order.
fn home_mediums() -> Vec<HomeMedium> {
    vec![
        HomeMedium::Dvd,
        HomeMedium::HdDvd,
        HomeMedium::BluRay,
        HomeMedium::BluRay3D,
        HomeMedium::UhdBluRay,
        HomeMedium::LaserDisc,
        HomeMedium::Vcd,
        HomeMedium::Umd,
        HomeMedium::Betamax,
        HomeMedium::Vhs,
        HomeMedium::DTheatre,
        HomeMedium::Streaming,
        HomeMedium::DigitalPurchase,
        HomeMedium::Broadcast,
        HomeMedium::Telecine,
    ]
}

/// The selection group for a stored home medium key, with `"other"` for custom
/// values that do not match a built-in key.
pub(crate) fn home_medium_group_for_key(key: &str) -> &'static str {
    home_mediums()
        .iter()
        .find(|medium| medium.key() == key)
        .map_or("other", HomeMedium::group_key)
}

/// The flag rules for every built-in home medium.
fn home_legal() -> Vec<HomeFormatLegality> {
    home_mediums()
        .iter()
        .map(|medium| {
            let (allowed_flags, forced_flags) = FLAG_KEYS
                .iter()
                .filter(|(_, flag)| medium.allows_flag(*flag))
                .map(|(key, flag)| {
                    (
                        (*key).to_owned(),
                        medium.forces_flag(*flag).then(|| (*key).to_owned()),
                    )
                })
                .fold((Vec::new(), Vec::new()), |mut acc, (key, forced)| {
                    acc.0.push(key.clone());
                    if let Some(forced) = forced {
                        acc.1.push(forced);
                    }
                    acc
                });
            HomeFormatLegality {
                medium: medium.key().to_owned(),
                allowed_flags,
                forced_flags,
            }
        })
        .collect()
}

/// The display label of a technology.
fn tech_label(projection: &Projection) -> String {
    match projection {
        Projection::Dci(dci) => match dci {
            Dci::Lamp2K => "2K xenon",
            Dci::Laser2K => "2K laser",
            Dci::Lamp4K => "4K xenon",
            Dci::Laser4K => "4K laser",
            Dci::Custom(id) => id,
        },
        Projection::Imax(imax) => match imax {
            Imax::Xenon2K => "2K xenon",
            Imax::Laser4KSingle => "4K single laser",
            Imax::Laser4KDual => "4K dual laser",
            Imax::Film70mm => "70mm",
            Imax::Custom(id) => id,
        },
        Projection::Film(film) => match film {
            Film::Mm16 => "16mm",
            Film::Mm35 => "35mm",
            Film::Mm70 => "70mm",
            Film::Custom(id) => id,
        },
    }
    .to_owned()
}

/// The display label of an auditorium class.
fn screen_label(screen: &ScreenClass) -> String {
    match screen {
        ScreenClass::Regular => "Regular",
        ScreenClass::Plf => "PLF",
        ScreenClass::Vip => "VIP",
        ScreenClass::FourDx => "4DX",
        ScreenClass::ScreenX => "ScreenX",
        ScreenClass::ImaxClassic => "1.43:1",
        ScreenClass::ImaxRetrofit => "1.90:1",
        ScreenClass::Ultra4Dx => "Ultra 4DX",
        ScreenClass::Custom(id) => id,
    }
    .to_owned()
}

/// The display label of a home release medium.
fn medium_label(medium: &HomeMedium) -> String {
    match medium {
        HomeMedium::Dvd => "DVD",
        HomeMedium::HdDvd => "HD DVD",
        HomeMedium::BluRay => "Blu-ray",
        HomeMedium::BluRay3D => "3D Blu-ray",
        HomeMedium::UhdBluRay => "4K Ultra HD Blu-ray",
        HomeMedium::LaserDisc => "LaserDisc",
        HomeMedium::Vcd => "VCD",
        HomeMedium::Umd => "UMD",
        HomeMedium::Vhs => "VHS",
        HomeMedium::Betamax => "Betamax",
        HomeMedium::DTheatre => "D-Theatre",
        HomeMedium::Streaming => "Streaming",
        HomeMedium::DigitalPurchase => "Digital purchase",
        HomeMedium::Broadcast => "Broadcast",
        HomeMedium::Telecine => "Telecine",
        HomeMedium::Custom(id) => id,
    }
    .to_owned()
}

/// The short log-card badge for a home medium.
fn medium_badge_label(medium: &HomeMedium) -> &'static str {
    match medium {
        HomeMedium::Dvd
        | HomeMedium::HdDvd
        | HomeMedium::BluRay
        | HomeMedium::BluRay3D
        | HomeMedium::UhdBluRay
        | HomeMedium::LaserDisc
        | HomeMedium::Vcd
        | HomeMedium::Umd => "DISC",
        HomeMedium::Vhs | HomeMedium::Betamax | HomeMedium::DTheatre => "TAPE",
        HomeMedium::Streaming | HomeMedium::DigitalPurchase => "DIGITAL",
        HomeMedium::Broadcast => "BROADCAST",
        HomeMedium::Telecine => "TELECINE",
        HomeMedium::Custom(_) => "HOME",
    }
}

impl Format {
    /// The one-line display summary of the projection/medium and screen.
    ///
    /// Presentation flags are rendered separately as labelled pictographs.
    #[must_use]
    pub fn summary(&self) -> String {
        match self {
            Format::Theatre {
                projection, screen, ..
            } => [tech_label(projection), screen_label(screen)].join(" · "),
            Format::Home { medium, .. } => medium_label(medium),
        }
    }

    /// The short badge shown before a log card's format summary.
    ///
    /// Theatre viewings use the projection family; home viewings use the
    /// medium category (`DISC`, `TAPE`, `DIGITAL`, `BROADCAST`, `TELECINE`),
    /// with `HOME` for unknown legacy custom media.
    #[must_use]
    pub fn badge_label(&self) -> &'static str {
        match self {
            Format::Theatre { projection, .. } => match projection {
                Projection::Dci(_) => "DCI",
                Projection::Imax(_) => "IMAX",
                Projection::Film(_) => "FILM",
            },
            Format::Home { medium, .. } => medium_badge_label(medium),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::{format_catalog, home_mediums};
    use crate::domain::{Dci, Film, Flag, Format, HomeMedium, Imax, Projection, ScreenClass};
    use crate::error::Error;

    /// Build the concrete projection for `(family, technology)`.
    fn projection(family: &str, technology: &str) -> Projection {
        match (family, technology) {
            ("dci", "2k_lamp") => Projection::Dci(Dci::Lamp2K),
            ("dci", "2k_laser") => Projection::Dci(Dci::Laser2K),
            ("dci", "4k_lamp") => Projection::Dci(Dci::Lamp4K),
            ("dci", _) => Projection::Dci(Dci::Laser4K),
            ("imax", "2k_xenon") => Projection::Imax(Imax::Xenon2K),
            ("imax", "4k_single_laser") => Projection::Imax(Imax::Laser4KSingle),
            ("imax", "4k_dual_laser") => Projection::Imax(Imax::Laser4KDual),
            ("imax", _) => Projection::Imax(Imax::Film70mm),
            ("film", "16mm") => Projection::Film(Film::Mm16),
            ("film", "35mm") => Projection::Film(Film::Mm35),
            ("film", _) => Projection::Film(Film::Mm70),
            (_, _) => unreachable!(),
        }
    }

    /// Build the concrete auditorium for a key.
    fn screen(key: &str) -> ScreenClass {
        match key {
            "regular" => ScreenClass::Regular,
            "plf" => ScreenClass::Plf,
            "vip" => ScreenClass::Vip,
            "4dx" => ScreenClass::FourDx,
            "screenx" => ScreenClass::ScreenX,
            "imax_class" => ScreenClass::ImaxClassic,
            "imax_retrofit" => ScreenClass::ImaxRetrofit,
            "ultra_4dx" => ScreenClass::Ultra4Dx,
            _ => unreachable!(),
        }
    }

    fn format_for(
        family: &str,
        technology: &str,
        screen_key: &str,
        three_d: bool,
        hfr: bool,
        dbox: bool,
    ) -> Format {
        Format::Theatre {
            projection: projection(family, technology),
            screen: screen(screen_key),
            three_d,
            hfr,
            dbox,
        }
    }

    #[test]
    fn every_legal_row_validates() {
        for row in format_catalog().legal {
            let format = format_for(
                &row.family,
                &row.technology,
                &row.screen,
                row.forced_flags.iter().any(|f| f == "three_d"),
                row.forced_flags.iter().any(|f| f == "hfr"),
                row.forced_flags.iter().any(|f| f == "dbox"),
            );
            assert!(
                format.validate().is_ok(),
                "legal row should validate: {row:?} -> {format:?}"
            );
        }
    }

    #[test]
    fn every_illegal_pair_is_rejected() {
        let catalog = format_catalog();
        for family in &catalog.families {
            for technology in &catalog.technologies[&family.key] {
                for candidate in [
                    "regular",
                    "plf",
                    "vip",
                    "4dx",
                    "screenx",
                    "imax_class",
                    "imax_retrofit",
                    "ultra_4dx",
                ] {
                    let legal = catalog.legal.iter().any(|row| {
                        row.family == family.key
                            && row.technology == technology.key
                            && row.screen == candidate
                    });
                    if legal {
                        continue;
                    }
                    let format =
                        format_for(&family.key, &technology.key, candidate, false, false, false);
                    assert!(
                        matches!(
                            format.validate(),
                            Err(Error::ProjectionScreenMismatch { .. })
                        ),
                        "illegal pair should be rejected: {family:?} {technology:?} {candidate}"
                    );
                }
            }
        }
    }

    #[test]
    fn disallowed_and_forced_flags_are_rejected() {
        let catalog = format_catalog();
        for row in &catalog.legal {
            for (key, flag, index) in [
                ("three_d", Flag::ThreeD, 0),
                ("hfr", Flag::Hfr, 1),
                ("dbox", Flag::Dbox, 2),
            ] {
                let forced = row.forced_flags.iter().any(|f| f == key);
                let allowed = row.allowed_flags.iter().any(|f| f == key);
                if !allowed {
                    let mut on = [
                        row.forced_flags.iter().any(|f| f == "three_d"),
                        row.forced_flags.iter().any(|f| f == "hfr"),
                        row.forced_flags.iter().any(|f| f == "dbox"),
                    ];
                    on[index] = true;
                    let format = format_for(
                        &row.family,
                        &row.technology,
                        &row.screen,
                        on[0],
                        on[1],
                        on[2],
                    );
                    assert!(
                        matches!(format.validate(), Err(Error::FlagMismatch { flag: bad, .. }) if bad == flag),
                        "disallowed flag should be rejected: {row:?} {key}"
                    );
                }
                if forced {
                    // Leaving the forced flag off is rejected.
                    let format = format_for(
                        &row.family,
                        &row.technology,
                        &row.screen,
                        false,
                        false,
                        false,
                    );
                    assert!(
                        matches!(format.validate(), Err(Error::FlagMismatch { flag: bad, .. }) if bad == flag),
                        "missing forced flag should be rejected: {row:?} {key}"
                    );
                }
            }
        }
    }

    #[test]
    fn summary_matches_labels() {
        assert_eq!(
            Format::Home {
                medium: HomeMedium::BluRay,
                three_d: false,
                hfr: false,
            }
            .summary(),
            "Blu-ray"
        );
        assert_eq!(
            format_for("dci", "4k_laser", "plf", true, false, false).summary(),
            "4K laser · PLF"
        );
        assert_eq!(
            format_for("imax", "4k_dual_laser", "imax_class", true, true, false).summary(),
            "4K dual laser · 1.43:1"
        );
        assert_eq!(
            Format::Home {
                medium: HomeMedium::Custom("VHS".into()),
                three_d: false,
                hfr: false,
            }
            .summary(),
            "VHS"
        );
    }

    #[test]
    fn home_flag_rules_are_catalogued_and_validated() {
        let catalog = format_catalog();
        let by_medium = |key: &str| {
            catalog
                .home_legal
                .iter()
                .find(|row| row.medium == key)
                .unwrap()
        };
        assert_eq!(by_medium("bluray_3d").allowed_flags, ["three_d"]);
        assert_eq!(by_medium("bluray_3d").forced_flags, ["three_d"]);
        assert_eq!(by_medium("uhd_bluray").allowed_flags, ["hfr"]);
        assert_eq!(by_medium("uhd_bluray").forced_flags, Vec::<String>::new());
        assert_eq!(by_medium("bluray").allowed_flags, Vec::<String>::new());

        let three_d = Format::Home {
            medium: HomeMedium::BluRay3D,
            three_d: true,
            hfr: false,
        };
        assert!(three_d.validate().is_ok());
        assert_eq!(three_d.summary(), "3D Blu-ray");

        let missing_three_d = Format::Home {
            medium: HomeMedium::BluRay3D,
            three_d: false,
            hfr: false,
        };
        assert!(matches!(
            missing_three_d.validate(),
            Err(Error::HomeFlagMismatch {
                flag: Flag::ThreeD,
                ..
            })
        ));

        let uhd_hfr = Format::Home {
            medium: HomeMedium::UhdBluRay,
            three_d: false,
            hfr: true,
        };
        assert!(uhd_hfr.validate().is_ok());

        let bluray_hfr = Format::Home {
            medium: HomeMedium::BluRay,
            three_d: false,
            hfr: true,
        };
        assert!(matches!(
            bluray_hfr.validate(),
            Err(Error::HomeFlagMismatch {
                flag: Flag::Hfr,
                ..
            })
        ));
    }

    #[test]
    fn home_mediums_are_grouped_and_new_formats_are_present() {
        let catalog = format_catalog();
        let groups: Vec<(&str, &str)> = catalog
            .medium_groups
            .iter()
            .map(|group| (group.key.as_str(), group.label.as_str()))
            .collect();
        assert_eq!(
            groups,
            [
                ("disc", "Disc"),
                ("tape", "Tape"),
                ("digital_broadcast", "Digital & broadcast")
            ]
        );
        let by_key = |key: &str| {
            catalog
                .mediums
                .iter()
                .find(|medium| medium.key == key)
                .unwrap()
        };
        for (key, label, group) in [
            ("vcd", "VCD", "disc"),
            ("umd", "UMD", "disc"),
            ("vhs", "VHS", "tape"),
            ("betamax", "Betamax", "tape"),
            ("d_theatre", "D-Theatre", "tape"),
            ("digital_purchase", "Digital purchase", "digital_broadcast"),
        ] {
            let medium = by_key(key);
            assert_eq!(medium.label, label);
            assert_eq!(medium.group, group);
        }
        for medium in &catalog.mediums {
            assert!(catalog.medium_groups.iter().any(|g| g.key == medium.group));
        }
        let mut keys: Vec<&str> = catalog.mediums.iter().map(|m| m.key.as_str()).collect();
        keys.sort_unstable();
        keys.dedup();
        assert_eq!(keys.len(), catalog.mediums.len());
    }

    #[test]
    fn home_medium_keys_roundtrip_through_json() {
        for medium in home_mediums() {
            let encoded = serde_json::to_string(&medium).unwrap();
            let decoded: HomeMedium = serde_json::from_str(&encoded).unwrap();
            assert_eq!(decoded, medium, "roundtrip failed for {encoded}");
        }
    }

    #[test]
    fn home_badges_distinguish_log_card_categories() {
        let badge = |medium| {
            Format::Home {
                medium,
                three_d: false,
                hfr: false,
            }
            .badge_label()
        };
        for medium in [
            HomeMedium::Dvd,
            HomeMedium::HdDvd,
            HomeMedium::BluRay,
            HomeMedium::BluRay3D,
            HomeMedium::UhdBluRay,
            HomeMedium::LaserDisc,
            HomeMedium::Vcd,
            HomeMedium::Umd,
        ] {
            assert_eq!(badge(medium), "DISC");
        }
        for medium in [HomeMedium::Vhs, HomeMedium::Betamax, HomeMedium::DTheatre] {
            assert_eq!(badge(medium), "TAPE");
        }
        assert_eq!(badge(HomeMedium::Streaming), "DIGITAL");
        assert_eq!(badge(HomeMedium::DigitalPurchase), "DIGITAL");
        assert_eq!(badge(HomeMedium::Broadcast), "BROADCAST");
        assert_eq!(badge(HomeMedium::Telecine), "TELECINE");
        assert_eq!(badge(HomeMedium::Custom("Reel".into())), "HOME");
        assert_eq!(
            format_for("dci", "4k_laser", "plf", false, false, false).badge_label(),
            "DCI"
        );
        assert_eq!(
            format_for("imax", "4k_dual_laser", "imax_class", false, false, false).badge_label(),
            "IMAX"
        );
        assert_eq!(
            format_for("film", "35mm", "regular", false, false, false).badge_label(),
            "FILM"
        );
    }

    #[test]
    fn film_projection_offers_16mm_alongside_35mm_and_70mm() {
        let catalog = format_catalog();
        let technologies: Vec<&str> = catalog.technologies["film"]
            .iter()
            .map(|option| option.key.as_str())
            .collect();
        assert_eq!(technologies, vec!["16mm", "35mm", "70mm"]);
        let sixteen = format_for("film", "16mm", "regular", false, false, false);
        sixteen.validate().unwrap();
        assert_eq!(sixteen.summary(), "16mm · Regular");
    }

    #[test]
    fn new_home_mediums_allow_no_presentation_flags() {
        let catalog = format_catalog();
        for key in [
            "vcd",
            "umd",
            "vhs",
            "betamax",
            "d_theatre",
            "digital_purchase",
        ] {
            let row = catalog
                .home_legal
                .iter()
                .find(|row| row.medium == key)
                .unwrap();
            assert!(
                row.allowed_flags.is_empty() && row.forced_flags.is_empty(),
                "{key} should not allow presentation flags"
            );
        }
    }

    #[test]
    fn motion_screens_force_no_flags() {
        let catalog = format_catalog();
        let mut seen = 0;
        for row in catalog
            .legal
            .iter()
            .filter(|row| row.screen == "4dx" || row.screen == "ultra_4dx")
        {
            seen += 1;
            assert!(row.allowed_flags.iter().any(|f| f == "three_d"));
            assert!(row.forced_flags.is_empty(), "{row:?} should force nothing");
        }
        assert_eq!(seen, 2 * catalog.technologies["dci"].len());
    }

    #[test]
    fn imax_offers_only_imax_auditoria() {
        let catalog = format_catalog();
        let imax = &catalog.screens["imax"];
        assert_eq!(imax.len(), 2);
        assert!(imax.iter().all(|s| s.key.starts_with("imax_")));
        assert_eq!(catalog.screens["film"].len(), 1);
    }
}
