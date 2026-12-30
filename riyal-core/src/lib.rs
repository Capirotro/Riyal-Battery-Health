use std::sync::Mutex;

/// Persistent low-latency EMA filter state for smooth Power Flow & Current readings.
struct FilterState {
    ema_power_w: f64,
    ema_current_ma: f64,
    has_sample: bool,
    sticky_unit_is_ma: i8, // -1 = unknown, 0 = µA, 1 = mA
    last_is_charging: bool,
}

impl FilterState {
    const fn new() -> Self {
        Self {
            ema_power_w: 0.0,
            ema_current_ma: 0.0,
            has_sample: false,
            sticky_unit_is_ma: -1,
            last_is_charging: false,
        }
    }
}

static FILTER: Mutex<FilterState> = Mutex::new(FilterState::new());

/// Output struct passed safely to the NDK JNI bridge.
#[repr(C)]
pub struct PowerMetrics {
    pub current_now_ma: f64,
    pub current_avg_ma: f64,
    pub signed_current_ma: f64,
    pub power_watts: f64,
    pub raw_power_watts: f64,
    pub pack_voltage_volts: f64,
    pub unit_is_ma: i32,
    pub effective_dual_cell_mult: f64,
}

/// Output struct for zero-regex native `dumpsys battery` parsing.
#[repr(C)]
pub struct DumpsysMetrics {
    pub level: i32,
    pub voltage_mv: i32,
    pub temp_tenths: i32,
    pub charge_counter_mah: f64,
    pub cycle_count: i32,
    pub health_code: i32,
    pub saved_asoc_pct: i32,
    pub saved_full_cap_mah: f64,
    pub saved_design_cap_mah: f64,
    pub found_any: i32,
}

/// Reset EMA smoothing (called when user flips polarity, cell mode, or resets data).
#[no_mangle]
pub extern "C" fn riyal_reset_filter() {
    if let Ok(mut st) = FILTER.lock() {
        *st = FilterState::new();
    }
}

/// Normalizes voltage to millivolts (handles rare V or µV OEM bugs).
fn normalize_voltage_mv(raw_mv: i32) -> f64 {
    if raw_mv <= 0 {
        return 0.0;
    }
    let v = raw_mv as f64;
    if v < 25.0 {
        // Reported in Volts (e.g., 4)
        v * 1000.0
    } else if v > 20_000.0 {
        // Reported in microvolts (e.g., 4_150_000)
        v / 1000.0
    } else {
        v
    }
}

/// Rock-solid unit detector (µA vs mA) that NEVER breaks at 10,000 mA during 80W/100W charging!
/// `oem_prefers_ma`: 1 for OnePlus/Oppo/Realme/OPlus/Vivo/iQOO or devices proven to use mA.
fn detect_unit_is_ma(raw_now: i64, raw_avg: i64, oem_prefers_ma: bool, prev: i8) -> bool {
    let abs_now = raw_now.unsigned_abs();
    let abs_avg = raw_avg.unsigned_abs();
    let peak = abs_now.max(abs_avg);

    // Clearly microamperes (> 35,000 cannot be mA in a smartphone — max SuperVOOC is ~15–20A = 20,000 mA)
    if peak > 35_000 {
        return false;
    }

    // Clearly milliamperes for known mA OEMs (OnePlus Nord 4 CPH2661, Oppo, Realme, etc.)
    if oem_prefers_ma && peak > 0 && peak <= 35_000 {
        return true;
    }

    // Keep sticky unit if previously locked and still physically plausible
    if prev == 1 && peak <= 30_000 {
        return true;
    }
    if prev == 0 && peak >= 1_500 {
        return false;
    }

    // Unknown OEM heuristic: small non-zero reading (< 15,000) is usually mA on modern fast-charge phones
    if (1..15_000).contains(&peak) {
        // Values between 1 and 15,000 on phones with no sticky history: treat as mA
        // (1 mA..15 A) rather than 0.001..15 mA which would be impossible during screen-on use.
        return true;
    }

    false
}

/// Computes accurate, sign-corrected, unit-normalized, dual-cell-aware, EMA-smoothed Power Flow.
#[no_mangle]
pub extern "C" fn riyal_compute_power(
    raw_current_now: i64,
    has_current_now: i32,
    raw_current_avg: i64,
    has_current_avg: i32,
    voltage_mv: i32,
    is_charging: i32,
    invert_sign: i32,
    oem_prefers_ma: i32,
    dual_cell_mode: i32, // 0 = auto, 1 = single-cell (1x), 2 = dual-cell single-voltage (2x)
    detected_dual_cell: i32,
    out: *mut PowerMetrics,
) {
    if out.is_null() {
        return;
    }

    let charging = is_charging != 0;
    let invert = invert_sign != 0;
    let oem_ma = oem_prefers_ma != 0;
    let norm_mv = normalize_voltage_mv(voltage_mv);

    let r_now = if has_current_now != 0 { raw_current_now } else { 0 };
    let r_avg = if has_current_avg != 0 { raw_current_avg } else { 0 };

    let mut st = match FILTER.lock() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };

    let unit_is_ma = if has_current_now != 0 || has_current_avg != 0 {
        let detected = detect_unit_is_ma(r_now, r_avg, oem_ma, st.sticky_unit_is_ma);
        st.sticky_unit_is_ma = if detected { 1 } else { 0 };
        detected
    } else {
        oem_ma
    };

    let scale = if unit_is_ma { 1.0 } else { 1000.0 };

    let mag_now_ma = if has_current_now != 0 && r_now != 0 {
        (r_now.abs() as f64) / scale
    } else if has_current_avg != 0 && r_avg != 0 {
        (r_avg.abs() as f64) / scale
    } else {
        0.0
    };

    let mag_avg_ma = if has_current_avg != 0 && r_avg != 0 {
        (r_avg.abs() as f64) / scale
    } else {
        mag_now_ma
    };

    // Dual-cell multiplier:
    // If phone already reports 2S pack voltage (> 6.5V), NEVER double it!
    let already_pack_voltage = norm_mv >= 6500.0;
    let mult = if already_pack_voltage {
        1.0
    } else {
        match dual_cell_mode {
            2 => 2.0,
            1 => 1.0,
            _ => {
                if detected_dual_cell != 0 {
                    2.0
                } else {
                    1.0
                }
            }
        }
    };

    // Sign convention (matches Real Battery Health):
    // charging -> positive (+), discharging -> negative (-), flipped if user requests manual invert.
    let base_signed = if charging { mag_now_ma } else { -mag_now_ma };
    let signed_ma = if invert { -base_signed } else { base_signed };

    let pack_voltage_v = (norm_mv / 1000.0) * mult;
    let raw_watts = (mag_now_ma / 1000.0) * pack_voltage_v;

    // EMA smoothing (alpha = 0.35 on steady state, instant reset on charge/discharge transition)
    let state_changed = !st.has_sample || st.last_is_charging != charging;
    if state_changed || (raw_watts - st.ema_power_w).abs() > 12.0 {
        st.ema_power_w = raw_watts;
        st.ema_current_ma = mag_now_ma;
        st.has_sample = true;
        st.last_is_charging = charging;
    } else {
        let alpha = 0.35;
        st.ema_power_w = st.ema_power_w * (1.0 - alpha) + raw_watts * alpha;
        st.ema_current_ma = st.ema_current_ma * (1.0 - alpha) + mag_now_ma * alpha;
    }

    unsafe {
        *out = PowerMetrics {
            current_now_ma: st.ema_current_ma,
            current_avg_ma: mag_avg_ma,
            signed_current_ma: signed_ma,
            power_watts: st.ema_power_w,
            raw_power_watts: raw_watts,
            pack_voltage_volts: pack_voltage_v,
            unit_is_ma: if unit_is_ma { 1 } else { 0 },
            effective_dual_cell_mult: mult,
        };
    }
}

/// Estimates charge ETA in minutes with realistic CC/CV taper above 80%.
#[no_mangle]
pub extern "C" fn riyal_estimate_charge_minutes(
    current_level: i32,
    target_level: i32,
    full_cap_mah: f64,
    charge_current_ma: f64,
) -> i32 {
    if current_level >= target_level {
        return 0;
    }
    let ma = charge_current_ma.abs();
    if ma < 80.0 || full_cap_mah < 500.0 {
        return -1;
    }
    let needed_mah = full_cap_mah * ((target_level - current_level) as f64 / 100.0);
    let taper = if target_level > 80 { 1.18 } else { 1.04 };
    let mins = ((needed_mah / ma) * 60.0 * taper).round() as i32;
    mins.clamp(1, 600)
}

/// Converts Android PowerManager.getThermalHeadroom(0) into clean 0..100 "Before It Slows Down %".
#[no_mangle]
pub extern "C" fn riyal_thermal_room_percent(headroom: f32) -> i32 {
    if headroom.is_nan() || headroom <= 0.0 {
        return -1;
    }
    let pct = (((1.15 - headroom) / 0.65) * 100.0).round() as i32;
    pct.clamp(0, 100)
}

/// Fast zero-regex `dumpsys battery` parser in Rust.
#[no_mangle]
pub extern "C" fn riyal_parse_dumpsys(utf8_ptr: *const u8, len: usize, out: *mut DumpsysMetrics) {
    if out.is_null() {
        return;
    }
    let mut res = DumpsysMetrics {
        level: -1,
        voltage_mv: -1,
        temp_tenths: -1,
        charge_counter_mah: -1.0,
        cycle_count: -1,
        health_code: -1,
        saved_asoc_pct: -1,
        saved_full_cap_mah: -1.0,
        saved_design_cap_mah: -1.0,
        found_any: 0,
    };
    if utf8_ptr.is_null() || len == 0 {
        unsafe { *out = res; }
        return;
    }
    let slice = unsafe { std::slice::from_raw_parts(utf8_ptr, len) };
    let text = match std::str::from_utf8(slice) {
        Ok(s) => s,
        Err(_) => {
            unsafe { *out = res; }
            return;
        }
    };

    for line in text.lines() {
        let trimmed = line.trim();
        let (raw_k, raw_v) = match trimmed.split_once(':').or_else(|| trimmed.split_once('=')) {
            Some(pair) => pair,
            None => continue,
        };
        let key = raw_k.trim().to_ascii_lowercase();
        let num_str: String = raw_v
            .chars()
            .filter(|c| c.is_ascii_digit() || *c == '.' || *c == '-')
            .collect();
        let num = match num_str.parse::<f64>() {
            Ok(v) if v.is_finite() => v,
            _ => continue,
        };

        if key == "level" {
            res.level = num as i32;
            res.found_any = 1;
        } else if key == "voltage" {
            res.voltage_mv = num as i32;
            res.found_any = 1;
        } else if key == "temperature" {
            res.temp_tenths = num as i32;
            res.found_any = 1;
        } else if key == "charge counter" {
            res.charge_counter_mah = if num > 20_000.0 { num / 1000.0 } else { num };
            res.found_any = 1;
        } else if key == "health" {
            res.health_code = num as i32;
        } else if key == "msavedbatteryasoc" && (1.0..=120.0).contains(&num) {
            res.saved_asoc_pct = num as i32;
            res.found_any = 1;
        } else if (key.contains("cycle") || key == "msavedbatteryusage") && res.cycle_count < 0 {
            let candidate = if key == "msavedbatteryusage" && num > 10_000.0 {
                (num / 100.0) as i32
            } else {
                num as i32
            };
            if (0..=10_000).contains(&candidate) {
                res.cycle_count = candidate;
                res.found_any = 1;
            }
        } else if key.contains("charge_full_design") || key == "design capacity" {
            res.saved_design_cap_mah = if num > 25_000.0 { num / 1000.0 } else { num };
            res.found_any = 1;
        } else if key.contains("charge_full") || key == "full capacity" {
            res.saved_full_cap_mah = if num > 25_000.0 { num / 1000.0 } else { num };
            res.found_any = 1;
        }
    }

    unsafe { *out = res; }
}

/// Evaluates dual-cell (2S) detection ratio from accumulated charge delta vs reported current integration.
/// Returns 1 if dual-cell (2x power) is confidently detected, 0 otherwise.
#[no_mangle]
pub extern "C" fn riyal_detect_dual_cell(
    level_delta: i32,
    design_capacity_mah: f64,
    integrated_current_mah: f64,
    voltage_mv: i32,
) -> i32 {
    if voltage_mv >= 6500 {
        // Already reporting full 2S pack voltage, no 2x multiplier needed
        return 0;
    }
    if level_delta < 4 || design_capacity_mah < 3500.0 || integrated_current_mah < 20.0 {
        return -1; // Need more data
    }
    let expected_mah = design_capacity_mah * (level_delta as f64 / 100.0);
    let ratio = expected_mah / integrated_current_mah;
    if (1.55..=2.8).contains(&ratio) {
        1
    } else if (0.55..=1.35).contains(&ratio) {
        0
    } else {
        -1
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn zero_metrics() -> PowerMetrics {
        PowerMetrics {
            current_now_ma: 0.0,
            current_avg_ma: 0.0,
            signed_current_ma: 0.0,
            power_watts: 0.0,
            raw_power_watts: 0.0,
            pack_voltage_volts: 0.0,
            unit_is_ma: 0,
            effective_dual_cell_mult: 1.0,
        }
    }

    #[test]
    fn nord4_supervooc_and_normal_ma() {
        riyal_reset_filter();
        let mut out = zero_metrics();
        // CPH2661 screenshot: -834 mA @ 3829 mV while charging (2S detected)
        riyal_compute_power(-834, 1, -834, 1, 3829, 1, 0, 1, 0, 1, &mut out);
        assert_eq!(out.unit_is_ma, 1);
        assert_eq!(out.effective_dual_cell_mult, 2.0);
        assert!(out.signed_current_ma > 800.0);
        assert!((out.pack_voltage_volts - 7.658).abs() < 0.01);
        assert!((out.raw_power_watts - 6.386).abs() < 0.05);

        // SuperVOOC 10,500 mA @ 4200 mV (2S single-cell reported V -> ~88.2 W)
        riyal_compute_power(10_500, 1, 10_200, 1, 4200, 1, 0, 1, 0, 1, &mut out);
        assert_eq!(out.unit_is_ma, 1);
        assert!((out.raw_power_watts - 88.2).abs() < 0.5);
    }

    #[test]
    fn zero_current_now_falls_back_to_avg() {
        riyal_reset_filter();
        let mut out = zero_metrics();
        riyal_compute_power(0, 1, 6500, 1, 4000, 1, 0, 1, 0, 1, &mut out);
        assert!((out.current_now_ma - 6500.0).abs() < 0.1);
        assert!((out.raw_power_watts - 52.0).abs() < 0.1);
    }

    #[test]
    fn microamp_and_pack_voltage_never_double() {
        riyal_reset_filter();
        let mut out = zero_metrics();
        // -2,500,000 uA = 2500 mA @ 7700 mV (already 2S pack V -> mult = 1.0)
        riyal_compute_power(-2_500_000, 1, -2_500_000, 1, 7700, 1, 0, 0, 2, 1, &mut out);
        assert_eq!(out.unit_is_ma, 0);
        assert_eq!(out.effective_dual_cell_mult, 1.0);
        assert!((out.raw_power_watts - 19.25).abs() < 0.05);
    }

    #[test]
    fn dumpsys_eta_thermal_and_dual_cell() {
        let sample = "Current Battery Service state:\n  level: 54\n  voltage: 3912\n  temperature: 334\n  Charge counter: 2970000\n  mSavedBatteryAsoc: 96\n  mSavedBatteryUsage: 14200\n  charge_full: 5300000\n  charge_full_design: 5500000\n";
        let mut dm = DumpsysMetrics {
            level: -1, voltage_mv: -1, temp_tenths: -1, charge_counter_mah: -1.0,
            cycle_count: -1, health_code: -1, saved_asoc_pct: -1,
            saved_full_cap_mah: -1.0, saved_design_cap_mah: -1.0, found_any: 0,
        };
        riyal_parse_dumpsys(sample.as_ptr(), sample.len(), &mut dm);
        assert_eq!(dm.found_any, 1);
        assert_eq!(dm.level, 54);
        assert_eq!(dm.voltage_mv, 3912);
        assert_eq!(dm.temp_tenths, 334);
        assert_eq!(dm.saved_asoc_pct, 96);
        assert_eq!(dm.cycle_count, 142);
        assert!((dm.saved_full_cap_mah - 5300.0).abs() < 0.1);
        assert!((dm.saved_design_cap_mah - 5500.0).abs() < 0.1);

        assert!(riyal_estimate_charge_minutes(20, 80, 5500.0, 5500.0) > 30);
        assert_eq!(riyal_estimate_charge_minutes(85, 80, 5500.0, 5500.0), 0);
        assert!(riyal_thermal_room_percent(0.8) > 40);
        assert_eq!(riyal_detect_dual_cell(10, 5500.0, 275.0, 3900), 1);
        assert_eq!(riyal_detect_dual_cell(10, 5500.0, 550.0, 3900), 0);
        assert_eq!(riyal_detect_dual_cell(10, 5500.0, 275.0, 7700), 0);
    }
}

