//! Ecualizador de diez bandas con los mismos ajustes que el móvil, como filtros de mpv.

pub const BANDS: [u32; 10] = [32, 64, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
/// Posiciones del desplegable de Ajustes.
pub const CUSTOM: i32 = 5;
const ROCK: [f32; 10] = [4.0, 3.0, 1.0, -1.0, -2.0, -1.0, 1.0, 3.0, 4.0, 4.0];

fn peak(frequency: u32, gain: f32, q: f32) -> String {
    format!("equalizer=f={frequency}:t=q:w={q}:g={gain:.1}")
}

/// El valor de la propiedad `af` de mpv; vacío = sin filtros.
pub fn filter(preset: i32, custom: &[f32]) -> String {
    let graphic = |gains: &[f32]| -> (f32, Vec<String>) {
        let filters = BANDS.iter().zip(gains).filter(|(_, g)| g.abs() >= 0.05).map(|(f, g)| peak(*f, *g, 1.4));
        // El preamp justo para no saturar.
        (-gains.iter().fold(0.0f32, |max, g| max.max(*g)), filters.collect())
    };
    let (preamp, filters) = match preset {
        1 => (-5.0, vec!["bass=f=105:t=q:w=0.7:g=6".to_string()]),
        2 => (-4.0, vec!["treble=f=8000:t=q:w=0.7:g=5".to_string()]),
        3 => (-3.0, vec!["bass=f=120:t=q:w=0.7:g=-2".to_string(), peak(2500, 3.0, 1.0), peak(7000, -1.0, 2.0)]),
        4 => graphic(&ROCK),
        CUSTOM => graphic(custom),
        _ => (0.0, Vec::new()),
    };
    if filters.is_empty() {
        return String::new();
    }
    format!("lavfi=[volume={preamp:.1}dB,{}]", filters.join(","))
}

#[cfg(test)]
mod tests {
    #[test]
    fn filters() {
        assert_eq!(super::filter(0, &[0.0; 10]), "");
        assert_eq!(super::filter(super::CUSTOM, &[0.0; 10]), "");
        let mut gains = [0.0; 10];
        gains[0] = 3.0;
        assert_eq!(super::filter(super::CUSTOM, &gains), "lavfi=[volume=-3.0dB,equalizer=f=32:t=q:w=1.4:g=3.0]");
    }
}
