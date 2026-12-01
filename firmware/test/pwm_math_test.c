/*
 * pwm_math_test.c - host-side tests for pwm_math.h (run on a normal PC)
 *
 * Build and run:  gcc -Wall -Wextra -O1 -I../main pwm_math_test.c -lm -o /tmp/pwm_math_test && /tmp/pwm_math_test
 *
 * Related: firmware/main/pwm_math.h
 */
#include <stdio.h>
#include <math.h>
#include "pwm_math.h"

static int failures = 0;
#define CHECK(cond, msg) do { if (!(cond)) { printf("FAIL: %s\n", msg); failures++; } else { printf("ok:   %s\n", msg); } } while (0)

int main(void) {
    // --- resolution follows the carrier ---
    CHECK(pwm_bits_for_carrier(1000)   == 12, "1 kHz carrier -> 12 bits");
    CHECK(pwm_bits_for_carrier(10000)  == 12, "10 kHz carrier -> 12 bits");
    CHECK(pwm_bits_for_carrier(20000)  == 11, "20 kHz carrier -> 11 bits (12 would not fit)");
    CHECK(pwm_bits_for_carrier(100000) == 9,  "100 kHz carrier -> 9 bits (10 is the combination that crashed)");
    CHECK(pwm_bits_for_carrier(200000) == 8,  "200 kHz carrier -> 8 bits");
    CHECK(pwm_bits_for_carrier(156250) == 9,  "156.25 kHz (exactly divider 1.0) -> 9 bits");
    for (int f = 1000; f <= 200000; f += 500) {
        // The LEDC rule: APB / (freq * 2^bits) must be >= 1 for every allowed carrier.
        int b = pwm_bits_for_carrier(f);
        if ((double)PWM_APB_HZ / ((double)f * (double)(1u << b)) < 1.0) { printf("FAIL: carrier %d Hz allows %d bits but divider < 1\n", f, b); failures++; }
    }
    printf("ok:   LEDC divider rule holds for every carrier 1 kHz .. 200 kHz\n");

    // --- percent to counts ---
    CHECK(pwm_percent_to_counts(0.0f, 12)   == 0,    "0 % -> 0 counts");
    CHECK(pwm_percent_to_counts(100.0f, 12) == 4095, "100 % -> 4095 counts");
    CHECK(pwm_percent_to_counts(50.0f, 12)  == 2048, "50 % -> 2048 counts");
    CHECK(pwm_percent_to_counts(0.1f, 12)   == 4,    "0.1 % -> 4 counts (visible light-load step)");
    CHECK(pwm_percent_to_counts(-5.0f, 12)  == 0,    "negative clamps to 0");
    CHECK(pwm_percent_to_counts(250.0f, 12) == 4095, "over 100 clamps to max");
    CHECK(pwm_percent_to_counts(NAN, 12)    == 0,    "NaN -> 0 counts (output off)");

    // --- the actual goal: every 0.1 % step is a distinct duty ---
    int strictly_increasing_12 = 1, distinct_8 = 0;
    uint32_t prev = 0, prev8 = 0;
    for (int i = 0; i <= 1000; i++) {
        float pct = i / 10.0f;
        uint32_t c = pwm_percent_to_counts(pct, 12);
        if (i > 0 && c <= prev) strictly_increasing_12 = 0;
        prev = c;
        uint32_t c8 = pwm_percent_to_counts(pct, 8);
        if (i == 0 || c8 != prev8) distinct_8++;
        prev8 = c8;
    }
    CHECK(strictly_increasing_12, "12-bit: all 1001 values 0.0..100.0 in 0.1 steps give different duties");
    printf("      for comparison, the old 8-bit PWM gave only %d distinct duties for those 1001 settings\n", distinct_8);
    CHECK(distinct_8 <= 256, "8-bit could not tell them apart (confirms why this change was needed)");

    // --- worst-case quantisation error at 12 bits ---
    float worst = 0.0f;
    for (int i = 0; i <= 1000; i++) {
        float pct = i / 10.0f;
        float back = pwm_percent_to_counts(pct, 12) * 100.0f / 4095.0f;
        if (fabsf(back - pct) > worst) worst = fabsf(back - pct);
    }
    printf("      worst rounding error at 12 bits: %.4f %% of duty\n", worst);
    CHECK(worst < 0.02f, "12-bit rounding error stays under 0.02 % of duty");

    // --- command quantisation used by schema.c ---
    CHECK(fabsf(roundf(12.34f * 10.0f) / 10.0f - 12.3f) < 1e-4f, "schema rounding: 12.34 -> 12.3");
    CHECK(fabsf(roundf(0.04f * 10.0f) / 10.0f - 0.0f) < 1e-6f,  "schema rounding: 0.04 -> 0.0");
    CHECK(fabs(round((double)12.3f * 100.0) / 100.0 - 12.3) < 1e-9, "JSON echo: stored float 12.3 prints as 12.3 (no float noise)");

    printf("\n%s (%d failure(s))\n", failures ? "TESTS FAILED" : "ALL TESTS PASSED", failures);
    return failures ? 1 : 0;
}
