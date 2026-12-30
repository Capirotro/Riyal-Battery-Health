#include <jni.h>
#include <stdint.h>
#include <stddef.h>

typedef struct {
    double current_now_ma;
    double current_avg_ma;
    double signed_current_ma;
    double power_watts;
    double raw_power_watts;
    double pack_voltage_volts;
    int32_t unit_is_ma;
    double effective_dual_cell_mult;
} PowerMetrics;

typedef struct {
    int32_t level;
    int32_t voltage_mv;
    int32_t temp_tenths;
    double charge_counter_mah;
    int32_t cycle_count;
    int32_t health_code;
    int32_t saved_asoc_pct;
    double saved_full_cap_mah;
    double saved_design_cap_mah;
    int32_t found_any;
} DumpsysMetrics;

extern void riyal_reset_filter(void);
extern void riyal_compute_power(
    int64_t raw_current_now,
    int32_t has_current_now,
    int64_t raw_current_avg,
    int32_t has_current_avg,
    int32_t voltage_mv,
    int32_t is_charging,
    int32_t invert_sign,
    int32_t oem_prefers_ma,
    int32_t dual_cell_mode,
    int32_t detected_dual_cell,
    PowerMetrics* out
);
extern int32_t riyal_estimate_charge_minutes(
    int32_t current_level,
    int32_t target_level,
    double full_cap_mah,
    double charge_current_ma
);
extern int32_t riyal_thermal_room_percent(float headroom);
extern void riyal_parse_dumpsys(const uint8_t* utf8_ptr, size_t len, DumpsysMetrics* out);
extern int32_t riyal_detect_dual_cell(
    int32_t level_delta,
    double design_capacity_mah,
    double integrated_current_mah,
    int32_t voltage_mv
);

JNIEXPORT jstring JNICALL
Java_com_riyal_batteryhealth_nativecore_RustCore_nativeVersion(JNIEnv* env, jobject thiz) {
    (void)thiz;
    return (*env)->NewStringUTF(env, "Rust Core 1.0 (native JNI)");
}

JNIEXPORT void JNICALL
Java_com_riyal_batteryhealth_nativecore_RustCore_nativeResetFilter(JNIEnv* env, jobject thiz) {
    (void)env;
    (void)thiz;
    riyal_reset_filter();
}

JNIEXPORT jdoubleArray JNICALL
Java_com_riyal_batteryhealth_nativecore_RustCore_nativeComputePower(
    JNIEnv* env,
    jobject thiz,
    jlong raw_current_now,
    jboolean has_current_now,
    jlong raw_current_avg,
    jboolean has_current_avg,
    jint voltage_mv,
    jboolean is_charging,
    jboolean invert_sign,
    jboolean oem_prefers_ma,
    jint dual_cell_mode,
    jboolean detected_dual_cell
) {
    (void)thiz;
    PowerMetrics m;
    riyal_compute_power(
        (int64_t)raw_current_now,
        has_current_now ? 1 : 0,
        (int64_t)raw_current_avg,
        has_current_avg ? 1 : 0,
        (int32_t)voltage_mv,
        is_charging ? 1 : 0,
        invert_sign ? 1 : 0,
        oem_prefers_ma ? 1 : 0,
        (int32_t)dual_cell_mode,
        detected_dual_cell ? 1 : 0,
        &m
    );
    jdouble buf[8] = {
        m.current_now_ma,
        m.current_avg_ma,
        m.signed_current_ma,
        m.power_watts,
        m.raw_power_watts,
        m.pack_voltage_volts,
        (jdouble)m.unit_is_ma,
        m.effective_dual_cell_mult
    };
    jdoubleArray arr = (*env)->NewDoubleArray(env, 8);
    if (arr != NULL) {
        (*env)->SetDoubleArrayRegion(env, arr, 0, 8, buf);
    }
    return arr;
}

JNIEXPORT jint JNICALL
Java_com_riyal_batteryhealth_nativecore_RustCore_nativeEstimateChargeMinutes(
    JNIEnv* env, jobject thiz, jint cur, jint target, jdouble full_cap_mah, jdouble charge_ma
) {
    (void)env;
    (void)thiz;
    return (jint)riyal_estimate_charge_minutes((int32_t)cur, (int32_t)target, (double)full_cap_mah, (double)charge_ma);
}

JNIEXPORT jint JNICALL
Java_com_riyal_batteryhealth_nativecore_RustCore_nativeThermalRoomPercent(
    JNIEnv* env, jobject thiz, jfloat headroom
) {
    (void)env;
    (void)thiz;
    return (jint)riyal_thermal_room_percent((float)headroom);
}

JNIEXPORT jdoubleArray JNICALL
Java_com_riyal_batteryhealth_nativecore_RustCore_nativeParseDumpsys(
    JNIEnv* env, jobject thiz, jstring text
) {
    (void)thiz;
    DumpsysMetrics m;
    if (text == NULL) {
        riyal_parse_dumpsys(NULL, 0, &m);
    } else {
        const char* chars = (*env)->GetStringUTFChars(env, text, NULL);
        jsize len = (*env)->GetStringUTFLength(env, text);
        if (chars != NULL && len > 0) {
            riyal_parse_dumpsys((const uint8_t*)chars, (size_t)len, &m);
        } else {
            riyal_parse_dumpsys(NULL, 0, &m);
        }
        if (chars != NULL) {
            (*env)->ReleaseStringUTFChars(env, text, chars);
        }
    }
    jdouble buf[10] = {
        (jdouble)m.level,
        (jdouble)m.voltage_mv,
        (jdouble)m.temp_tenths,
        m.charge_counter_mah,
        (jdouble)m.cycle_count,
        (jdouble)m.health_code,
        (jdouble)m.saved_asoc_pct,
        m.saved_full_cap_mah,
        m.saved_design_cap_mah,
        (jdouble)m.found_any
    };
    jdoubleArray arr = (*env)->NewDoubleArray(env, 10);
    if (arr != NULL) {
        (*env)->SetDoubleArrayRegion(env, arr, 0, 10, buf);
    }
    return arr;
}

JNIEXPORT jint JNICALL
Java_com_riyal_batteryhealth_nativecore_RustCore_nativeDetectDualCell(
    JNIEnv* env, jobject thiz, jint level_delta, jdouble design_mah, jdouble integrated_mah, jint voltage_mv
) {
    (void)env;
    (void)thiz;
    return (jint)riyal_detect_dual_cell((int32_t)level_delta, (double)design_mah, (double)integrated_mah, (int32_t)voltage_mv);
}
