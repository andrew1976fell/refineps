/*
 * pwm_math.h - pure PWM maths (no ESP-IDF dependencies, unit-testable on a PC)
 *
 * The LEDC duty resolution is chosen from the carrier frequency, because the
 * LEDC timer needs   APB_clk / (freq * 2^bits) >= 1.   At the 1 kHz default
 * carrier that allows the 12-bit cap (4096 steps, ~0.024 % per step); at
 * 100 kHz it allows 9 bits; at 200 kHz, 8 bits. (10 bits at 100 kHz is the
 * combination that crashed ledc_timer_config - see CLAUDE.md bug #2.)
 *
 * Related: firmware/main/pwm.c, firmware/test/pwm_math_test.c
 */
#pragma once

#include <stdint.h>

#define PWM_MAX_BITS  12
#define PWM_APB_HZ    80000000u

// Highest LEDC duty resolution (1..PWM_MAX_BITS) the carrier frequency allows.
static inline int pwm_bits_for_carrier(int freq_hz) {
    if (freq_hz < 1) freq_hz = 1;
    uint32_t ratio = PWM_APB_HZ / (uint32_t)freq_hz;
    int bits = 1;
    while (bits < PWM_MAX_BITS && (1u << (bits + 1)) <= ratio) {
        bits++;
    }
    return bits;
}

// Largest LEDC count at a given resolution.
static inline uint32_t pwm_max_counts(int bits) {
    return (1u << bits) - 1u;
}

// Duty percent (0.0 - 100.0) to LEDC counts, rounded to the nearest count.
static inline uint32_t pwm_percent_to_counts(float pct, int bits) {
    uint32_t max = pwm_max_counts(bits);
    if (!(pct > 0.0f)) return 0;            // also catches NaN
    if (pct >= 100.0f) return max;
    uint32_t c = (uint32_t)(pct * (float)max / 100.0f + 0.5f);
    return c > max ? max : c;
}
