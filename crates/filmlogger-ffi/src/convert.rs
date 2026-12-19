//! Conversions between [`filmlogger_rs`] core types and this crate's uniffi DTOs.

use jiff::Timestamp;

use crate::types::{
    AppSnapshot, CastMember, Certification, Certifications, Collection, CollectionPart,
    CollectionRef, CountEntry, Dci, Film, FilmId, FilmListEntry, FilmMetadata, FilmPage, FilmStats,
    Format, FormatCatalog, FormatGroup, FormatLegality, FormatOption, FormatParts, Genre,
    HomeFormatLegality, HomeMedium, HomeMediumOption, Imax, LibraryFilm, LoggerError, Movie,
    MovieSummary, NewLogDetails, Projection, Rating, RatingBoard, RatingCounts, RewatchedFilm,
    ScreenClass, SearchPage, Settings, Stats, StatsScope, UpdateChannel, Venue, VenueCounts,
    WatchLog, YearCount,
};
use filmlogger_rs as core;

// --- Venue -----------------------------------------------------------------

impl From<Venue> for core::Venue {
    fn from(v: Venue) -> Self {
        match v {
            Venue::Theatre => core::Venue::Theatre,
            Venue::Home => core::Venue::Home,
        }
    }
}

impl From<core::Venue> for Venue {
    fn from(v: core::Venue) -> Self {
        match v {
            core::Venue::Theatre => Venue::Theatre,
            core::Venue::Home => Venue::Home,
        }
    }
}

// --- Rating ----------------------------------------------------------------

impl From<Rating> for core::Rating {
    fn from(r: Rating) -> Self {
        match r {
            Rating::Up => core::Rating::Up,
            Rating::Down => core::Rating::Down,
        }
    }
}

impl From<core::Rating> for Rating {
    fn from(r: core::Rating) -> Self {
        match r {
            core::Rating::Up => Rating::Up,
            core::Rating::Down => Rating::Down,
            _ => unreachable!(),
        }
    }
}

// --- RatingBoard ----------------------------------------------------------

impl From<core::RatingBoard> for RatingBoard {
    fn from(b: core::RatingBoard) -> Self {
        Self {
            region: b.region,
            name: b.name,
        }
    }
}

// --- FilmId ---------------------------------------------------------------

impl From<FilmId> for core::FilmId {
    fn from(f: FilmId) -> Self {
        match f {
            FilmId::Imdb { id } => core::FilmId::Imdb(id),
            FilmId::Tmdb { id } => core::FilmId::Tmdb(id),
        }
    }
}

impl From<core::FilmId> for FilmId {
    fn from(f: core::FilmId) -> Self {
        match f {
            core::FilmId::Imdb(id) => FilmId::Imdb { id },
            core::FilmId::Tmdb(id) => FilmId::Tmdb { id },
        }
    }
}

// --- Dci -------------------------------------------------------------------

impl From<Dci> for core::Dci {
    fn from(d: Dci) -> Self {
        match d {
            Dci::Lamp2K => core::Dci::Lamp2K,
            Dci::Laser2K => core::Dci::Laser2K,
            Dci::Lamp4K => core::Dci::Lamp4K,
            Dci::Laser4K => core::Dci::Laser4K,
            Dci::Custom { id } => core::Dci::Custom(id),
        }
    }
}

impl From<core::Dci> for Dci {
    fn from(d: core::Dci) -> Self {
        match d {
            core::Dci::Lamp2K => Dci::Lamp2K,
            core::Dci::Laser2K => Dci::Laser2K,
            core::Dci::Lamp4K => Dci::Lamp4K,
            core::Dci::Laser4K => Dci::Laser4K,
            core::Dci::Custom(id) => Dci::Custom { id },
            _ => unreachable!(),
        }
    }
}

// --- Imax ------------------------------------------------------------------

impl From<Imax> for core::Imax {
    fn from(i: Imax) -> Self {
        match i {
            Imax::Xenon2K => core::Imax::Xenon2K,
            Imax::Laser4KSingle => core::Imax::Laser4KSingle,
            Imax::Laser4KDual => core::Imax::Laser4KDual,
            Imax::Film70mm => core::Imax::Film70mm,
            Imax::Custom { id } => core::Imax::Custom(id),
        }
    }
}

impl From<core::Imax> for Imax {
    fn from(i: core::Imax) -> Self {
        match i {
            core::Imax::Xenon2K => Imax::Xenon2K,
            core::Imax::Laser4KSingle => Imax::Laser4KSingle,
            core::Imax::Laser4KDual => Imax::Laser4KDual,
            core::Imax::Film70mm => Imax::Film70mm,
            core::Imax::Custom(id) => Imax::Custom { id },
            _ => unreachable!(),
        }
    }
}

// --- Film ------------------------------------------------------------------

impl From<Film> for core::Film {
    fn from(f: Film) -> Self {
        match f {
            Film::Mm16 => core::Film::Mm16,
            Film::Mm35 => core::Film::Mm35,
            Film::Mm70 => core::Film::Mm70,
            Film::Custom { id } => core::Film::Custom(id),
        }
    }
}

impl From<core::Film> for Film {
    fn from(f: core::Film) -> Self {
        match f {
            core::Film::Mm16 => Film::Mm16,
            core::Film::Mm35 => Film::Mm35,
            core::Film::Mm70 => Film::Mm70,
            core::Film::Custom(id) => Film::Custom { id },
            _ => unreachable!(),
        }
    }
}

// --- ScreenClass ----------------------------------------------------------

impl From<ScreenClass> for core::ScreenClass {
    fn from(s: ScreenClass) -> Self {
        match s {
            ScreenClass::Regular => core::ScreenClass::Regular,
            ScreenClass::Plf => core::ScreenClass::Plf,
            ScreenClass::Vip => core::ScreenClass::Vip,
            ScreenClass::FourDx => core::ScreenClass::FourDx,
            ScreenClass::ScreenX => core::ScreenClass::ScreenX,
            ScreenClass::ImaxClassic => core::ScreenClass::ImaxClassic,
            ScreenClass::ImaxRetrofit => core::ScreenClass::ImaxRetrofit,
            ScreenClass::Ultra4Dx => core::ScreenClass::Ultra4Dx,
            ScreenClass::Custom { id } => core::ScreenClass::Custom(id),
        }
    }
}

impl From<core::ScreenClass> for ScreenClass {
    fn from(s: core::ScreenClass) -> Self {
        match s {
            core::ScreenClass::Regular => ScreenClass::Regular,
            core::ScreenClass::Plf => ScreenClass::Plf,
            core::ScreenClass::Vip => ScreenClass::Vip,
            core::ScreenClass::FourDx => ScreenClass::FourDx,
            core::ScreenClass::ScreenX => ScreenClass::ScreenX,
            core::ScreenClass::ImaxClassic => ScreenClass::ImaxClassic,
            core::ScreenClass::ImaxRetrofit => ScreenClass::ImaxRetrofit,
            core::ScreenClass::Ultra4Dx => ScreenClass::Ultra4Dx,
            core::ScreenClass::Custom(id) => ScreenClass::Custom { id },
            _ => unreachable!(),
        }
    }
}

// --- HomeMedium ------------------------------------------------------------

impl From<HomeMedium> for core::HomeMedium {
    fn from(m: HomeMedium) -> Self {
        match m {
            HomeMedium::Dvd => core::HomeMedium::Dvd,
            HomeMedium::HdDvd => core::HomeMedium::HdDvd,
            HomeMedium::BluRay => core::HomeMedium::BluRay,
            HomeMedium::BluRay3D => core::HomeMedium::BluRay3D,
            HomeMedium::UhdBluRay => core::HomeMedium::UhdBluRay,
            HomeMedium::LaserDisc => core::HomeMedium::LaserDisc,
            HomeMedium::Vcd => core::HomeMedium::Vcd,
            HomeMedium::Umd => core::HomeMedium::Umd,
            HomeMedium::Vhs => core::HomeMedium::Vhs,
            HomeMedium::Betamax => core::HomeMedium::Betamax,
            HomeMedium::DTheatre => core::HomeMedium::DTheatre,
            HomeMedium::Streaming => core::HomeMedium::Streaming,
            HomeMedium::DigitalPurchase => core::HomeMedium::DigitalPurchase,
            HomeMedium::Broadcast => core::HomeMedium::Broadcast,
            HomeMedium::Telecine => core::HomeMedium::Telecine,
            HomeMedium::Custom { id } => core::HomeMedium::Custom(id),
        }
    }
}

impl From<core::HomeMedium> for HomeMedium {
    fn from(m: core::HomeMedium) -> Self {
        match m {
            core::HomeMedium::Dvd => HomeMedium::Dvd,
            core::HomeMedium::HdDvd => HomeMedium::HdDvd,
            core::HomeMedium::BluRay => HomeMedium::BluRay,
            core::HomeMedium::BluRay3D => HomeMedium::BluRay3D,
            core::HomeMedium::UhdBluRay => HomeMedium::UhdBluRay,
            core::HomeMedium::LaserDisc => HomeMedium::LaserDisc,
            core::HomeMedium::Vcd => HomeMedium::Vcd,
            core::HomeMedium::Umd => HomeMedium::Umd,
            core::HomeMedium::Vhs => HomeMedium::Vhs,
            core::HomeMedium::Betamax => HomeMedium::Betamax,
            core::HomeMedium::DTheatre => HomeMedium::DTheatre,
            core::HomeMedium::Streaming => HomeMedium::Streaming,
            core::HomeMedium::DigitalPurchase => HomeMedium::DigitalPurchase,
            core::HomeMedium::Broadcast => HomeMedium::Broadcast,
            core::HomeMedium::Telecine => HomeMedium::Telecine,
            core::HomeMedium::Custom(id) => HomeMedium::Custom { id },
            _ => unreachable!(),
        }
    }
}

// --- Projection ------------------------------------------------------------

impl From<Projection> for core::Projection {
    fn from(p: Projection) -> Self {
        match p {
            Projection::Dci { dci } => core::Projection::Dci(dci.into()),
            Projection::Imax { imax } => core::Projection::Imax(imax.into()),
            Projection::Film { film } => core::Projection::Film(film.into()),
        }
    }
}

impl From<core::Projection> for Projection {
    fn from(p: core::Projection) -> Self {
        match p {
            core::Projection::Dci(dci) => Projection::Dci { dci: dci.into() },
            core::Projection::Imax(imax) => Projection::Imax { imax: imax.into() },
            core::Projection::Film(film) => Projection::Film { film: film.into() },
            _ => unreachable!(),
        }
    }
}

// --- Format ----------------------------------------------------------------

impl From<Format> for core::Format {
    fn from(f: Format) -> Self {
        match f {
            Format::Theatre {
                projection,
                screen,
                three_d,
                hfr,
                dbox,
            } => core::Format::Theatre {
                projection: projection.into(),
                screen: screen.into(),
                three_d,
                hfr,
                dbox,
            },
            Format::Home {
                medium,
                three_d,
                hfr,
            } => core::Format::Home {
                medium: medium.into(),
                three_d,
                hfr,
            },
        }
    }
}

impl From<core::Format> for Format {
    fn from(f: core::Format) -> Self {
        match f {
            core::Format::Theatre {
                projection,
                screen,
                three_d,
                hfr,
                dbox,
            } => Format::Theatre {
                projection: projection.into(),
                screen: screen.into(),
                three_d,
                hfr,
                dbox,
            },
            core::Format::Home {
                medium,
                three_d,
                hfr,
            } => Format::Home {
                medium: medium.into(),
                three_d,
                hfr,
            },
            _ => unreachable!(),
        }
    }
}

// --- Format parts ---------------------------------------------------------
//
// The Kotlin picker is catalog-driven and works with string keys. Both
// directions live here so a core key rename cannot leave Android behind.

/// The venue defaults for a fresh selection: DCI 2K xenon, a regular
/// auditorium, and Blu-ray.
fn default_parts() -> FormatParts {
    FormatParts {
        family: "dci".to_owned(),
        technology: "2k_lamp".to_owned(),
        technology_custom: String::new(),
        screen: "regular".to_owned(),
        screen_custom: String::new(),
        medium: "bluray".to_owned(),
        medium_custom: String::new(),
        three_d: false,
        hfr: false,
        dbox: false,
    }
}

/// `(family, technology, custom technology id)` for a projection.
fn projection_parts(projection: &Projection) -> (String, String, String) {
    match projection {
        Projection::Dci { dci } => {
            let (technology, custom) = dci_parts(dci);
            ("dci".to_owned(), technology, custom)
        }
        Projection::Imax { imax } => {
            let (technology, custom) = imax_parts(imax);
            ("imax".to_owned(), technology, custom)
        }
        Projection::Film { film } => {
            let (technology, custom) = film_parts(film);
            ("film".to_owned(), technology, custom)
        }
    }
}

fn dci_parts(dci: &Dci) -> (String, String) {
    match dci {
        Dci::Lamp2K => ("2k_lamp".to_owned(), String::new()),
        Dci::Laser2K => ("2k_laser".to_owned(), String::new()),
        Dci::Lamp4K => ("4k_lamp".to_owned(), String::new()),
        Dci::Laser4K => ("4k_laser".to_owned(), String::new()),
        Dci::Custom { id } => ("custom".to_owned(), id.clone()),
    }
}

fn imax_parts(imax: &Imax) -> (String, String) {
    match imax {
        Imax::Xenon2K => ("2k_xenon".to_owned(), String::new()),
        Imax::Laser4KSingle => ("4k_single_laser".to_owned(), String::new()),
        Imax::Laser4KDual => ("4k_dual_laser".to_owned(), String::new()),
        Imax::Film70mm => ("70mm".to_owned(), String::new()),
        Imax::Custom { id } => ("custom".to_owned(), id.clone()),
    }
}

fn film_parts(film: &Film) -> (String, String) {
    match film {
        Film::Mm16 => ("16mm".to_owned(), String::new()),
        Film::Mm35 => ("35mm".to_owned(), String::new()),
        Film::Mm70 => ("70mm".to_owned(), String::new()),
        Film::Custom { id } => ("custom".to_owned(), id.clone()),
    }
}

fn screen_parts(screen: &ScreenClass) -> (String, String) {
    match screen {
        ScreenClass::Regular => ("regular".to_owned(), String::new()),
        ScreenClass::Plf => ("plf".to_owned(), String::new()),
        ScreenClass::Vip => ("vip".to_owned(), String::new()),
        ScreenClass::FourDx => ("4dx".to_owned(), String::new()),
        ScreenClass::ScreenX => ("screenx".to_owned(), String::new()),
        ScreenClass::ImaxClassic => ("imax_class".to_owned(), String::new()),
        ScreenClass::ImaxRetrofit => ("imax_retrofit".to_owned(), String::new()),
        ScreenClass::Ultra4Dx => ("ultra_4dx".to_owned(), String::new()),
        ScreenClass::Custom { id } => ("custom".to_owned(), id.clone()),
    }
}

fn medium_parts(medium: &HomeMedium) -> (String, String) {
    match medium {
        HomeMedium::Dvd => ("dvd".to_owned(), String::new()),
        HomeMedium::HdDvd => ("hd_dvd".to_owned(), String::new()),
        HomeMedium::BluRay => ("bluray".to_owned(), String::new()),
        HomeMedium::BluRay3D => ("bluray_3d".to_owned(), String::new()),
        HomeMedium::UhdBluRay => ("uhd_bluray".to_owned(), String::new()),
        HomeMedium::LaserDisc => ("laserdisc".to_owned(), String::new()),
        HomeMedium::Vcd => ("vcd".to_owned(), String::new()),
        HomeMedium::Umd => ("umd".to_owned(), String::new()),
        HomeMedium::Vhs => ("vhs".to_owned(), String::new()),
        HomeMedium::Betamax => ("betamax".to_owned(), String::new()),
        HomeMedium::DTheatre => ("d_theatre".to_owned(), String::new()),
        HomeMedium::Streaming => ("streaming".to_owned(), String::new()),
        HomeMedium::DigitalPurchase => ("digital_purchase".to_owned(), String::new()),
        HomeMedium::Broadcast => ("broadcast".to_owned(), String::new()),
        HomeMedium::Telecine => ("telecine".to_owned(), String::new()),
        HomeMedium::Custom { id } => ("custom".to_owned(), id.clone()),
    }
}

fn dci_from_key(key: &str, custom: &str) -> Dci {
    match key {
        k if k == core::Dci::Lamp2K.key() => Dci::Lamp2K,
        k if k == core::Dci::Laser2K.key() => Dci::Laser2K,
        k if k == core::Dci::Lamp4K.key() => Dci::Lamp4K,
        k if k == core::Dci::Laser4K.key() => Dci::Laser4K,
        _ => Dci::Custom {
            id: custom.to_owned(),
        },
    }
}

fn imax_from_key(key: &str, custom: &str) -> Imax {
    match key {
        k if k == core::Imax::Xenon2K.key() => Imax::Xenon2K,
        k if k == core::Imax::Laser4KSingle.key() => Imax::Laser4KSingle,
        k if k == core::Imax::Laser4KDual.key() => Imax::Laser4KDual,
        k if k == core::Imax::Film70mm.key() => Imax::Film70mm,
        _ => Imax::Custom {
            id: custom.to_owned(),
        },
    }
}

fn film_from_key(key: &str, custom: &str) -> Film {
    match key {
        k if k == core::Film::Mm16.key() => Film::Mm16,
        k if k == core::Film::Mm35.key() => Film::Mm35,
        k if k == core::Film::Mm70.key() => Film::Mm70,
        _ => Film::Custom {
            id: custom.to_owned(),
        },
    }
}

fn screen_from_key(key: &str, custom: &str) -> ScreenClass {
    match key {
        k if k == core::ScreenClass::Regular.key() => ScreenClass::Regular,
        k if k == core::ScreenClass::Plf.key() => ScreenClass::Plf,
        k if k == core::ScreenClass::Vip.key() => ScreenClass::Vip,
        k if k == core::ScreenClass::FourDx.key() => ScreenClass::FourDx,
        k if k == core::ScreenClass::ScreenX.key() => ScreenClass::ScreenX,
        k if k == core::ScreenClass::ImaxClassic.key() => ScreenClass::ImaxClassic,
        k if k == core::ScreenClass::ImaxRetrofit.key() => ScreenClass::ImaxRetrofit,
        k if k == core::ScreenClass::Ultra4Dx.key() => ScreenClass::Ultra4Dx,
        _ => ScreenClass::Custom {
            id: custom.to_owned(),
        },
    }
}

fn medium_from_key(key: &str, custom: &str) -> HomeMedium {
    match key {
        k if k == core::HomeMedium::Dvd.key() => HomeMedium::Dvd,
        k if k == core::HomeMedium::HdDvd.key() => HomeMedium::HdDvd,
        k if k == core::HomeMedium::BluRay.key() => HomeMedium::BluRay,
        k if k == core::HomeMedium::BluRay3D.key() => HomeMedium::BluRay3D,
        k if k == core::HomeMedium::UhdBluRay.key() => HomeMedium::UhdBluRay,
        k if k == core::HomeMedium::LaserDisc.key() => HomeMedium::LaserDisc,
        k if k == core::HomeMedium::Vcd.key() => HomeMedium::Vcd,
        k if k == core::HomeMedium::Umd.key() => HomeMedium::Umd,
        k if k == core::HomeMedium::Vhs.key() => HomeMedium::Vhs,
        k if k == core::HomeMedium::Betamax.key() => HomeMedium::Betamax,
        k if k == core::HomeMedium::DTheatre.key() => HomeMedium::DTheatre,
        k if k == core::HomeMedium::Streaming.key() => HomeMedium::Streaming,
        k if k == core::HomeMedium::DigitalPurchase.key() => HomeMedium::DigitalPurchase,
        k if k == core::HomeMedium::Broadcast.key() => HomeMedium::Broadcast,
        k if k == core::HomeMedium::Telecine.key() => HomeMedium::Telecine,
        _ => HomeMedium::Custom {
            id: custom.to_owned(),
        },
    }
}

/// Flatten a stored format (or the venue's defaults) into catalog keys.
///
/// A format whose venue does not match `venue` yields the defaults.
#[must_use]
pub fn format_parts(format: Option<Format>, venue: Venue) -> FormatParts {
    let mut parts = default_parts();
    match (venue, format) {
        (
            Venue::Theatre,
            Some(Format::Theatre {
                projection,
                screen,
                three_d,
                hfr,
                dbox,
            }),
        ) => {
            let (family, technology, technology_custom) = projection_parts(&projection);
            let (screen_key, screen_custom) = screen_parts(&screen);
            parts.family = family;
            parts.technology = technology;
            parts.technology_custom = technology_custom;
            parts.screen = screen_key;
            parts.screen_custom = screen_custom;
            parts.three_d = three_d;
            parts.hfr = hfr;
            parts.dbox = dbox;
        }
        (
            Venue::Home,
            Some(Format::Home {
                medium,
                three_d,
                hfr,
            }),
        ) => {
            let (medium_key, medium_custom) = medium_parts(&medium);
            parts.medium = medium_key;
            parts.medium_custom = medium_custom;
            parts.three_d = three_d;
            parts.hfr = hfr;
        }
        _ => {}
    }
    parts
}

/// Build the format for `venue` from flattened catalog keys.
///
/// Fields the venue does not use are ignored: `medium*` for a theatre
/// viewing, and the projection/screen fields for a home viewing.
#[must_use]
pub fn format_from_parts(parts: &FormatParts, venue: Venue) -> Format {
    if venue == Venue::Home {
        Format::Home {
            medium: medium_from_key(&parts.medium, &parts.medium_custom),
            three_d: parts.three_d,
            hfr: parts.hfr,
        }
    } else {
        let projection = match parts.family.as_str() {
            "imax" => Projection::Imax {
                imax: imax_from_key(&parts.technology, &parts.technology_custom),
            },
            "film" => Projection::Film {
                film: film_from_key(&parts.technology, &parts.technology_custom),
            },
            _ => Projection::Dci {
                dci: dci_from_key(&parts.technology, &parts.technology_custom),
            },
        };
        Format::Theatre {
            projection,
            screen: screen_from_key(&parts.screen, &parts.screen_custom),
            three_d: parts.three_d,
            hfr: parts.hfr,
            dbox: parts.dbox,
        }
    }
}

/// Parse a canonical film key (`tt0137523` / `tmdb:550`).
///
/// # Errors
///
/// Returns [`LoggerError::InvalidFilmId`] if `key` is not a valid film key.
pub fn film_id_from_key(key: &str) -> Result<FilmId, LoggerError> {
    core::FilmId::from_key(key)
        .map(Into::into)
        .map_err(LoggerError::from)
}

/// The canonical storage/display key for a film id.
#[must_use]
pub fn film_key_of(film_id: &FilmId) -> String {
    let film_id: core::FilmId = film_id.clone().into();
    film_id.key()
}

// --- Certifications -------------------------------------------------------

impl From<Certifications> for core::Certifications {
    fn from(c: Certifications) -> Self {
        let mut certifications = core::Certifications::default();
        for value in c.values {
            certifications.insert(value.region, value.rating);
        }
        certifications
    }
}

impl From<core::Certifications> for Certifications {
    fn from(c: core::Certifications) -> Self {
        Self {
            values: c
                .iter()
                .map(|(region, rating)| Certification {
                    region: region.to_owned(),
                    rating: rating.to_owned(),
                })
                .collect(),
        }
    }
}

// --- WatchLog -------------------------------------------------------------

impl WatchLog {
    /// Convert this DTO back to a core [`core::WatchLog`].
    ///
    /// # Errors
    ///
    /// Returns [`LoggerError::Serde`] if `watched_at` is not a valid RFC 3339
    /// timestamp.
    pub fn to_core(&self) -> Result<core::WatchLog, LoggerError> {
        let watched_at = self
            .watched_at
            .parse::<Timestamp>()
            .map_err(|e| LoggerError::Serde {
                detail: format!("invalid watched_at: {e}"),
            })?;
        Ok(core::WatchLog {
            id: self.id,
            film_id: self.film_id.clone().into(),
            imdb_id: self.imdb_id.clone(),
            tmdb_id: self.tmdb_id,
            title: self.title.clone(),
            release_year: self.release_year,
            poster_path: self.poster_path.clone(),
            certifications: self.certifications.clone().map(Into::into),
            venue: self.venue.into(),
            watched_at,
            timezone: self.timezone.clone(),
            notes: self.notes.clone(),
            rating: self.rating.map(Into::into),
            rewatch: self.rewatch,
            watch_count: self.watch_count,
            format: self.format.clone().map(Into::into),
            format_summary: self.format_summary.clone(),
        })
    }
}

impl From<core::WatchLog> for WatchLog {
    fn from(l: core::WatchLog) -> Self {
        Self {
            id: l.id,
            film_id: l.film_id.into(),
            imdb_id: l.imdb_id,
            tmdb_id: l.tmdb_id,
            title: l.title,
            release_year: l.release_year,
            poster_path: l.poster_path,
            certifications: l.certifications.map(Into::into),
            venue: l.venue.into(),
            watched_at: l.watched_at.to_string(),
            timezone: l.timezone,
            notes: l.notes,
            rating: l.rating.map(Into::into),
            rewatch: l.rewatch,
            watch_count: l.watch_count,
            format: l.format.map(Into::into),
            format_summary: l.format_summary,
        }
    }
}

// --- Genre -----------------------------------------------------------------

impl From<core::Genre> for Genre {
    fn from(g: core::Genre) -> Self {
        Self {
            id: g.id,
            name: g.name,
        }
    }
}

// --- Movie ---------------------------------------------------------------

impl From<core::Movie> for Movie {
    fn from(m: core::Movie) -> Self {
        Self {
            id: m.id,
            title: m.title,
            original_title: m.original_title,
            original_language: m.original_language,
            release_date: m.release_date,
            runtime: m.runtime,
            genres: m.genres.into_iter().map(Into::into).collect(),
            overview: m.overview,
            tagline: m.tagline,
            status: m.status,
            poster_path: m.poster_path,
            backdrop_path: m.backdrop_path,
            vote_average: m.vote_average,
            vote_count: m.vote_count,
            imdb_id: m.imdb_id,
            popularity: m.popularity,
            adult: m.adult,
            certifications: m.certifications.map(Into::into),
            cast: m.cast.into_iter().map(Into::into).collect(),
            collection: m.collection.map(Into::into),
        }
    }
}

// --- MovieSummary --------------------------------------------------------

impl From<core::MovieSummary> for MovieSummary {
    fn from(m: core::MovieSummary) -> Self {
        Self {
            id: m.id,
            title: m.title,
            original_title: m.original_title,
            original_language: m.original_language,
            release_date: m.release_date,
            overview: m.overview,
            genre_ids: m.genre_ids,
            poster_path: m.poster_path,
            backdrop_path: m.backdrop_path,
            vote_average: m.vote_average,
            vote_count: m.vote_count,
            popularity: m.popularity,
            adult: m.adult,
        }
    }
}

// --- SearchPage ----------------------------------------------------------

impl From<core::SearchPage> for SearchPage {
    fn from(p: core::SearchPage) -> Self {
        Self {
            page: p.page,
            results: p.results.into_iter().map(Into::into).collect(),
            total_pages: p.total_pages,
            total_results: p.total_results,
        }
    }
}

// --- Stats -----------------------------------------------------------------

impl From<core::VenueCounts> for VenueCounts {
    fn from(v: core::VenueCounts) -> Self {
        Self {
            theatre: u32::try_from(v.theatre).unwrap_or(u32::MAX),
            home: u32::try_from(v.home).unwrap_or(u32::MAX),
        }
    }
}

impl From<StatsScope> for core::StatsScope {
    fn from(scope: StatsScope) -> Self {
        match scope {
            StatsScope::AllTime => Self::AllTime,
            StatsScope::ThisYear => Self::ThisYear,
            StatsScope::Last12Months => Self::Last12Months,
            StatsScope::Year { year } => Self::Year(year),
        }
    }
}

impl From<core::Stats> for Stats {
    fn from(s: core::Stats) -> Self {
        Self {
            total_viewings: u32::try_from(s.total_viewings).unwrap_or(u32::MAX),
            distinct_films: u32::try_from(s.distinct_films).unwrap_or(u32::MAX),
            viewings_by_venue: s.viewings_by_venue.into(),
            viewings_by_year: year_counts(s.viewings_by_year),
            viewings_by_month: s
                .viewings_by_month
                .into_iter()
                .map(|month| CountEntry {
                    key: month.month,
                    count: u32::try_from(month.count).unwrap_or(u32::MAX),
                })
                .collect(),
            viewings_by_projection_family: count_entries(s.viewings_by_projection_family),
            viewings_by_medium: count_entries(s.viewings_by_medium),
            viewings_by_home_group: count_entries(s.viewings_by_home_group),
            viewings_by_flag: count_entries(s.viewings_by_flag),
            ratings: s.ratings.into(),
            viewings_by_genre: count_entries(s.viewings_by_genre),
            films_by_certification: count_entries(s.films_by_certification),
            viewings_by_decade: count_entries(s.viewings_by_decade),
            total_runtime_minutes: u32::try_from(s.total_runtime_minutes).unwrap_or(u32::MAX),
            runtime_known_viewings: u32::try_from(s.runtime_known_viewings).unwrap_or(u32::MAX),
            viewings_with_genre_data: u32::try_from(s.viewings_with_genre_data).unwrap_or(u32::MAX),
            viewings_with_release_year: u32::try_from(s.viewings_with_release_year)
                .unwrap_or(u32::MAX),
            rewatches: u32::try_from(s.rewatches).unwrap_or(u32::MAX),
            rewatched_films: u32::try_from(s.rewatched_films).unwrap_or(u32::MAX),
            top_rewatched_films: s.top_rewatched_films.into_iter().map(Into::into).collect(),
            rewatches_by_year: year_counts(s.rewatches_by_year),
            first_viewed_at: s.first_viewed_at.map(|d| d.to_string()),
            last_viewed_at: s.last_viewed_at.map(|d| d.to_string()),
        }
    }
}

impl From<core::RewatchedFilm> for RewatchedFilm {
    fn from(f: core::RewatchedFilm) -> Self {
        Self {
            film_id: f.film_id.into(),
            title: f.title,
            repeat_viewings: u32::try_from(f.repeat_viewings).unwrap_or(u32::MAX),
        }
    }
}

impl From<core::RatingCounts> for RatingCounts {
    fn from(r: core::RatingCounts) -> Self {
        Self {
            up: u32::try_from(r.up).unwrap_or(u32::MAX),
            down: u32::try_from(r.down).unwrap_or(u32::MAX),
            unrated: u32::try_from(r.unrated).unwrap_or(u32::MAX),
        }
    }
}

/// Convert a breakdown map into ordered `(key, count)` entries.
fn count_entries(map: std::collections::BTreeMap<String, usize>) -> Vec<CountEntry> {
    map.into_iter()
        .map(|(key, count)| CountEntry {
            key,
            count: u32::try_from(count).unwrap_or(u32::MAX),
        })
        .collect()
}

/// Convert a year map into ascending year counts.
fn year_counts(map: std::collections::BTreeMap<i32, usize>) -> Vec<YearCount> {
    map.into_iter()
        .map(|(year, count)| YearCount {
            year,
            count: u32::try_from(count).unwrap_or(u32::MAX),
        })
        .collect()
}

// --- Settings ------------------------------------------------------------

impl From<core::Settings> for Settings {
    fn from(s: core::Settings) -> Self {
        Self {
            selected_board: s.selected_board,
            update_channel: s.update_channel.into(),
        }
    }
}

impl From<core::UpdateChannel> for UpdateChannel {
    fn from(channel: core::UpdateChannel) -> Self {
        match channel {
            core::UpdateChannel::Stable => Self::Stable,
            core::UpdateChannel::Prerelease => Self::Prerelease,
        }
    }
}

impl From<UpdateChannel> for core::UpdateChannel {
    fn from(channel: UpdateChannel) -> Self {
        match channel {
            UpdateChannel::Stable => Self::Stable,
            UpdateChannel::Prerelease => Self::Prerelease,
        }
    }
}

// --- Films and the library ------------------------------------------------

impl From<core::CastMember> for CastMember {
    fn from(c: core::CastMember) -> Self {
        Self {
            id: c.id,
            name: c.name,
            character: c.character,
            profile_path: c.profile_path,
            order: c.order,
        }
    }
}

impl From<core::CollectionRef> for CollectionRef {
    fn from(c: core::CollectionRef) -> Self {
        Self {
            id: c.id,
            name: c.name,
            poster_path: c.poster_path,
        }
    }
}

impl From<core::CollectionPart> for CollectionPart {
    fn from(p: core::CollectionPart) -> Self {
        Self {
            tmdb_id: p.tmdb_id,
            title: p.title,
            release_date: p.release_date,
            release_year: p.release_year,
            poster_path: p.poster_path,
        }
    }
}

impl From<core::Collection> for Collection {
    fn from(c: core::Collection) -> Self {
        Self {
            id: c.id,
            name: c.name,
            overview: c.overview,
            poster_path: c.poster_path,
            backdrop_path: c.backdrop_path,
            parts: c.parts.into_iter().map(Into::into).collect(),
        }
    }
}

impl From<core::FilmMetadata> for FilmMetadata {
    fn from(f: core::FilmMetadata) -> Self {
        Self {
            film_id: f.film_id.into(),
            tmdb_id: f.tmdb_id,
            imdb_id: f.imdb_id,
            title: f.title,
            original_title: f.original_title,
            release_date: f.release_date,
            release_year: f.release_year,
            runtime_minutes: f.runtime_minutes,
            overview: f.overview,
            tagline: f.tagline,
            original_language: f.original_language,
            poster_path: f.poster_path,
            backdrop_path: f.backdrop_path,
            vote_average: f.vote_average,
            vote_count: f.vote_count,
            popularity: f.popularity,
            adult: f.adult,
            genres: f.genres.into_iter().map(Into::into).collect(),
            cast: f.cast.into_iter().map(Into::into).collect(),
            certifications: f.certifications.map(Into::into),
            collection: f.collection.map(Into::into),
            favorite: f.favorite,
            watchlisted: f.watchlisted,
            metadata_refreshed_at: f.metadata_refreshed_at.map(|d| d.to_string()),
        }
    }
}

impl From<core::LibraryFilm> for LibraryFilm {
    fn from(f: core::LibraryFilm) -> Self {
        Self {
            film_id: f.film_id.into(),
            tmdb_id: f.tmdb_id,
            title: f.title,
            release_year: f.release_year,
            poster_path: f.poster_path,
            collection: f.collection.map(Into::into),
            favorite: f.favorite,
            watchlisted: f.watchlisted,
        }
    }
}

impl From<core::FilmListEntry> for FilmListEntry {
    fn from(e: core::FilmListEntry) -> Self {
        Self {
            film: e.film.into(),
            viewings: u32::try_from(e.viewings).unwrap_or(u32::MAX),
            last_watched_at: e.last_watched_at.map(|d| d.to_string()),
        }
    }
}

impl From<core::FilmStats> for FilmStats {
    fn from(s: core::FilmStats) -> Self {
        Self {
            viewings: u32::try_from(s.viewings).unwrap_or(u32::MAX),
            theatre: u32::try_from(s.theatre).unwrap_or(u32::MAX),
            home: u32::try_from(s.home).unwrap_or(u32::MAX),
            first_watched_at: s.first_watched_at.map(|d| d.to_string()),
            last_watched_at: s.last_watched_at.map(|d| d.to_string()),
            formats: count_entries(s.formats),
        }
    }
}

impl From<core::LibrarySnapshot> for AppSnapshot {
    fn from(s: core::LibrarySnapshot) -> Self {
        Self {
            logs: s.logs.into_iter().map(Into::into).collect(),
            films: s.films.into_iter().map(Into::into).collect(),
            stats: s.stats.into(),
            skipped_logs: u32::try_from(s.skipped_logs).unwrap_or(u32::MAX),
            settings: s.settings.into(),
            rating_boards: s.rating_boards.into_iter().map(Into::into).collect(),
        }
    }
}

impl From<core::FilmPage> for FilmPage {
    fn from(p: core::FilmPage) -> Self {
        Self {
            film: p.film.into(),
            logs: p.logs.into_iter().map(Into::into).collect(),
            stats: p.stats.into(),
        }
    }
}

// --- Format catalog --------------------------------------------------------

impl From<core::FormatOption> for FormatOption {
    fn from(o: core::FormatOption) -> Self {
        Self {
            key: o.key,
            label: o.label,
        }
    }
}

impl From<core::HomeMediumOption> for HomeMediumOption {
    fn from(o: core::HomeMediumOption) -> Self {
        Self {
            key: o.key,
            label: o.label,
            group: o.group,
        }
    }
}

impl From<core::HomeFormatLegality> for HomeFormatLegality {
    fn from(l: core::HomeFormatLegality) -> Self {
        Self {
            medium: l.medium,
            allowed_flags: l.allowed_flags,
            forced_flags: l.forced_flags,
        }
    }
}

impl From<core::FormatLegality> for FormatLegality {
    fn from(l: core::FormatLegality) -> Self {
        Self {
            family: l.family,
            technology: l.technology,
            screen: l.screen,
            allowed_flags: l.allowed_flags,
            forced_flags: l.forced_flags,
        }
    }
}

/// Convert a catalog's grouped options into ordered groups.
fn format_groups(
    groups: std::collections::BTreeMap<String, Vec<core::FormatOption>>,
) -> Vec<FormatGroup> {
    groups
        .into_iter()
        .map(|(key, options)| FormatGroup {
            key,
            options: options.into_iter().map(Into::into).collect(),
        })
        .collect()
}

impl From<core::FormatCatalog> for FormatCatalog {
    fn from(c: core::FormatCatalog) -> Self {
        Self {
            families: c.families.into_iter().map(Into::into).collect(),
            technologies: format_groups(c.technologies),
            screens: format_groups(c.screens),
            mediums: c.mediums.into_iter().map(Into::into).collect(),
            medium_groups: c.medium_groups.into_iter().map(Into::into).collect(),
            flag_labels: c.flag_labels.into_iter().map(Into::into).collect(),
            legal: c.legal.into_iter().map(Into::into).collect(),
            home_legal: c.home_legal.into_iter().map(Into::into).collect(),
        }
    }
}

impl NewLogDetails {
    /// Convert this DTO into the core details, parsing `watched_at`.
    ///
    /// # Errors
    ///
    /// Returns [`LoggerError::Serde`] if `watched_at` is not a valid RFC 3339
    /// timestamp.
    pub fn to_core(&self) -> Result<core::NewLogDetails, LoggerError> {
        let watched_at = match &self.watched_at {
            Some(value) => Some(value.parse::<Timestamp>().map_err(|e| LoggerError::Serde {
                detail: format!("invalid watched_at: {e}"),
            })?),
            None => None,
        };
        Ok(core::NewLogDetails {
            watched_at,
            timezone: self.timezone.clone(),
            notes: self.notes.clone(),
            rating: self.rating.map(Into::into),
        })
    }
}

// --- LoggerError ---------------------------------------------------------

/// Replace any `api_key=...` query value in a user-facing detail.
///
/// The core already classifies transport failures without their URL, so this is
/// defense in depth: a future error path must not be able to print the key.
fn redact_api_key(detail: &str) -> String {
    const MARKER: &str = "api_key=";
    if !detail.contains(MARKER) {
        return detail.to_owned();
    }
    let mut out = String::with_capacity(detail.len());
    let mut rest = detail;
    while let Some(position) = rest.find(MARKER) {
        out.push_str(&rest[..position + MARKER.len()]);
        out.push_str("***");
        rest = &rest[position + MARKER.len()..];
        let end = rest.find(['&', ' ', ')', '"', '\'']).unwrap_or(rest.len());
        rest = &rest[end..];
    }
    out.push_str(rest);
    out
}

impl From<core::Error> for LoggerError {
    fn from(e: core::Error) -> Self {
        match e {
            core::Error::Io(err) => LoggerError::Io {
                detail: err.to_string(),
            },
            core::Error::Sqlite(err) => LoggerError::Database {
                detail: err.to_string(),
            },
            core::Error::Serde(err) => LoggerError::Serde {
                detail: err.to_string(),
            },
            core::Error::Http { kind } => LoggerError::Http {
                detail: redact_api_key(&kind.to_string()),
            },
            core::Error::Api { status, message } => LoggerError::Api {
                status: i32::from(status),
                detail: redact_api_key(&message),
            },
            core::Error::FilmNotFound => LoggerError::FilmNotFound,
            core::Error::LogNotFound { id } => LoggerError::LogNotFound { id },
            core::Error::SchemaTooNew { version } => LoggerError::SchemaTooNew { version },
            core::Error::MigrationBackupFailed { path, detail } => LoggerError::Migration {
                detail: format!(
                    "could not create database backup at {}: {detail}",
                    path.display()
                ),
            },
            core::Error::MigrationFailed { backup, detail } => LoggerError::Migration {
                detail: format!(
                    "database migration failed; a backup was saved at {}: {detail}",
                    backup.display()
                ),
            },
            core::Error::NoCompiledApiKey => LoggerError::NoCompiledApiKey,
            core::Error::MissingFormat { venue } => LoggerError::MissingFormat {
                venue: venue.into(),
            },
            core::Error::VenueFormatMismatch { venue, format } => {
                LoggerError::VenueFormatMismatch {
                    venue: venue.into(),
                    format: serde_json::to_string(&format).unwrap_or_default(),
                }
            }
            core::Error::ProjectionScreenMismatch { projection, screen } => {
                LoggerError::ProjectionScreenMismatch {
                    detail: format!("projection {projection:?} does not run in screen {screen:?}"),
                }
            }
            core::Error::FlagMismatch {
                flag,
                projection,
                screen,
            } => LoggerError::FlagMismatch {
                detail: format!(
                    "flag {flag:?} does not match projection {projection:?} in screen {screen:?}"
                ),
            },
            core::Error::HomeFlagMismatch { medium, flag } => LoggerError::FlagMismatch {
                detail: format!("flag {flag:?} does not match home medium {medium:?}"),
            },
            core::Error::InvalidWatchCount { count } => LoggerError::InvalidWatchCount { count },
            core::Error::InvalidImport { detail } => LoggerError::InvalidImport { detail },
            core::Error::InvalidExport { detail } => LoggerError::InvalidExport { detail },
            core::Error::InvalidStatsScope { detail } => LoggerError::InvalidStatsScope { detail },
            core::Error::NoTmdbId { film_id } => LoggerError::NoTmdbId {
                film_id: film_id.into(),
            },
            core::Error::InvalidFilmId { value } => LoggerError::InvalidFilmId { value },
            core::Error::InvalidStoredLog { id } => LoggerError::InvalidStoredLog { id },
        }
    }
}

#[cfg(test)]
mod tests {
    use super::{
        default_parts, film_id_from_key, film_key_of, format_from_parts, format_parts,
        redact_api_key,
    };
    use crate::types::{
        Dci, Film, Format, FormatParts, HomeMedium, Imax, NewLogDetails, Projection, ScreenClass,
        UpdateChannel, Venue, WatchLog,
    };
    use filmlogger_rs as core;

    #[test]
    fn watched_at_roundtrips_as_rfc3339() {
        let mut log = core::WatchLog::now(
            core::FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            core::Venue::Home,
        );
        let watched_at = "2020-06-01T12:00:00Z".parse().unwrap();
        log.watched_at = watched_at;
        let ffi: WatchLog = log.into();
        assert_eq!(ffi.watched_at, "2020-06-01T12:00:00Z");
        let roundtrip = ffi.to_core().unwrap();
        assert_eq!(roundtrip.watched_at, watched_at);

        let legacy = NewLogDetails {
            watched_at: Some("2020-06-01T12:00:00+00:00".into()),
            timezone: None,
            notes: None,
            rating: None,
        };
        assert_eq!(legacy.to_core().unwrap().watched_at, Some(watched_at));
    }

    #[test]
    fn api_key_query_values_are_redacted() {
        let detail = "error sending request for url \
                      (https://api.themoviedb.org/3/movie/1?api_key=secret-value&language=en)";
        let redacted = redact_api_key(detail);
        assert!(!redacted.contains("secret-value"), "{redacted}");
        assert!(redacted.contains("api_key=***&language=en"), "{redacted}");
    }

    #[test]
    fn migration_failures_keep_the_backup_path_in_a_user_facing_variant() {
        let error = core::Error::MigrationFailed {
            backup: std::path::PathBuf::from("/tmp/watch_log.db.bak-v2"),
            detail: "disk full".to_owned(),
        };
        let converted: crate::types::LoggerError = error.into();
        assert!(matches!(
            converted,
            crate::types::LoggerError::Migration { .. }
        ));
        let message = converted.to_string();
        assert!(message.contains("watch_log.db.bak-v2"), "{message}");
        assert!(message.contains("disk full"), "{message}");
    }

    #[test]
    fn sanitized_http_errors_carry_no_detail() {
        let error = core::Error::Http {
            kind: core::HttpFailure::Connect,
        };
        let converted: crate::types::LoggerError = error.into();
        assert_eq!(converted.to_string(), "could not connect");
    }

    #[test]
    fn update_channel_roundtrip() {
        for channel in [core::UpdateChannel::Stable, core::UpdateChannel::Prerelease] {
            let ffi: UpdateChannel = channel.into();
            assert_eq!(core::UpdateChannel::from(ffi), channel);
        }
    }

    #[test]
    fn format_parts_roundtrip() {
        let catalog = core::format_catalog();
        for family in &catalog.families {
            for technology in &catalog.technologies[&family.key] {
                for screen in &catalog.screens[&family.key] {
                    let parts = FormatParts {
                        family: family.key.clone(),
                        technology: technology.key.clone(),
                        technology_custom: String::new(),
                        screen: screen.key.clone(),
                        screen_custom: String::new(),
                        ..default_parts()
                    };
                    let format = format_from_parts(&parts, Venue::Theatre);
                    assert_eq!(format_parts(Some(format), Venue::Theatre), parts);
                }
            }
        }
        for medium in &catalog.mediums {
            let parts = FormatParts {
                medium: medium.key.clone(),
                medium_custom: String::new(),
                ..default_parts()
            };
            let format = format_from_parts(&parts, Venue::Home);
            assert_eq!(format_parts(Some(format), Venue::Home), parts);
        }
    }

    #[test]
    fn format_custom_roundtrip() {
        let cases = [
            Format::Theatre {
                projection: Projection::Dci {
                    dci: Dci::Custom { id: "dci_x".into() },
                },
                screen: ScreenClass::Custom {
                    id: "screen_x".into(),
                },
                three_d: true,
                hfr: false,
                dbox: false,
            },
            Format::Theatre {
                projection: Projection::Imax {
                    imax: Imax::Custom {
                        id: "imax_x".into(),
                    },
                },
                screen: ScreenClass::ImaxClassic,
                three_d: false,
                hfr: true,
                dbox: false,
            },
            Format::Theatre {
                projection: Projection::Film {
                    film: Film::Custom {
                        id: "film_x".into(),
                    },
                },
                screen: ScreenClass::Regular,
                three_d: false,
                hfr: false,
                dbox: true,
            },
        ];
        for format in cases {
            let parts = format_parts(Some(format.clone()), Venue::Theatre);
            assert_eq!(format_from_parts(&parts, Venue::Theatre), format);
        }

        let home = Format::Home {
            medium: HomeMedium::Custom {
                id: "medium_x".into(),
            },
            three_d: false,
            hfr: true,
        };
        let parts = format_parts(Some(home.clone()), Venue::Home);
        assert_eq!(format_from_parts(&parts, Venue::Home), home);
    }

    #[test]
    fn format_badge_labels_home_and_theatre_formats() {
        let badge = |medium| {
            crate::format_badge(Some(Format::Home {
                medium,
                three_d: false,
                hfr: false,
            }))
        };
        assert_eq!(badge(HomeMedium::Umd), Some("DISC".to_owned()));
        assert_eq!(badge(HomeMedium::Vhs), Some("TAPE".to_owned()));
        assert_eq!(badge(HomeMedium::Betamax), Some("TAPE".to_owned()));
        assert_eq!(badge(HomeMedium::DTheatre), Some("TAPE".to_owned()));
        assert_eq!(
            badge(HomeMedium::DigitalPurchase),
            Some("DIGITAL".to_owned())
        );
        assert_eq!(badge(HomeMedium::Broadcast), Some("BROADCAST".to_owned()));
        assert_eq!(badge(HomeMedium::Telecine), Some("TELECINE".to_owned()));
        assert_eq!(
            badge(HomeMedium::Custom { id: "reel".into() }),
            Some("HOME".to_owned())
        );
        assert_eq!(crate::format_badge(None), None);
    }

    #[test]
    fn film_key_roundtrip() {
        for key in ["tt0137523", "tmdb:550"] {
            let film_id = film_id_from_key(key).unwrap();
            assert_eq!(film_key_of(&film_id), key);
        }
        assert!(film_id_from_key("tmdb:abc").is_err());
    }
}
