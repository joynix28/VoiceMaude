// SPDX-License-Identifier: MIT
// VoiceMaude — égaliseur deux bandes, appliqué sur le PCM converti.
//
// Le moteur natif ne fournit pas d'EQ ; ce filtre biquad (shelves RBJ)
// s'exécute dans ConversionService.stream juste avant le gain de sortie.
// Il est volontairement simple et sans allocation par bloc :
//   - graves  : low shelf à 220 Hz
//   - aigus  : high shelf à 4,2 kHz
// Gains en dB (-12..+12, 0 = bypass). Les coefficients sont recalculés
// uniquement quand une valeur change ; l'état du filtre est conservé entre
// les blocs pour éviter les clics.

package com.joynix28.voicemaude;

final class AudioEq {
    private final Shelf bass = new Shelf();
    private final Shelf treble = new Shelf();
    private int bassDb = Integer.MIN_VALUE;
    private int trebleDb = Integer.MIN_VALUE;

    AudioEq(int sampleRate) {
        // Le moteur travaille à 48 kHz ; sampleRate est gardé pour documenter le contrat.
        bass.design(220.0, 0, true);
        treble.design(4200.0, 0, false);
        bassDb = 0;
        trebleDb = 0;
    }

    /** Met à jour les deux gains (dB) ; ne fait rien si les valeurs sont inchangées. */
    void setGains(int bassDb, int trebleDb) {
        int b = Math.max(-12, Math.min(12, bassDb));
        int t = Math.max(-12, Math.min(12, trebleDb));
        if (b != this.bassDb) {
            this.bassDb = b;
            bass.design(220.0, b, true);
        }
        if (t != this.trebleDb) {
            this.trebleDb = t;
            treble.design(4200.0, t, false);
        }
    }

    /** Applique les deux shelves en place. */
    void process(float[] samples) {
        if (bassDb == 0 && trebleDb == 0) return;
        for (int i = 0; i < samples.length; i++) {
            float value = samples[i];
            if (bassDb != 0) value = bass.process(value);
            if (trebleDb != 0) value = treble.process(value);
            samples[i] = Math.max(-1f, Math.min(1f, value));
        }
    }

    private static final class Shelf {
        private double b0 = 1, b1, b2, a1, a2;
        private double x1, x2, y1, y2;

        /** Conceit un shelf RBJ (S=1). Low shelf si low=true, high shelf sinon. */
        void design(double frequency, int gainDb, boolean low) {
            double a = Math.pow(10.0, gainDb / 40.0);
            double w0 = 2.0 * Math.PI * frequency / 48000.0;
            double cos = Math.cos(w0);
            double sin = Math.sin(w0);
            double alpha = (sin / 2.0) * Math.sqrt(2.0);
            double twoSqrtAAlpha = 2.0 * Math.sqrt(a) * alpha;
            double b0, b1, b2, a0, a1, a2;
            if (low) {
                b0 = a * ((a + 1) - (a - 1) * cos + twoSqrtAAlpha);
                b1 = 2 * a * ((a - 1) - (a + 1) * cos);
                b2 = a * ((a + 1) - (a - 1) * cos - twoSqrtAAlpha);
                a0 = (a + 1) + (a - 1) * cos + twoSqrtAAlpha;
                a1 = -2 * ((a - 1) + (a + 1) * cos);
                a2 = (a + 1) + (a - 1) * cos - twoSqrtAAlpha;
            } else {
                b0 = a * ((a + 1) + (a - 1) * cos + twoSqrtAAlpha);
                b1 = -2 * a * ((a - 1) + (a + 1) * cos);
                b2 = a * ((a + 1) + (a - 1) * cos - twoSqrtAAlpha);
                a0 = (a + 1) - (a - 1) * cos + twoSqrtAAlpha;
                a1 = 2 * ((a - 1) - (a + 1) * cos);
                a2 = (a + 1) - (a - 1) * cos - twoSqrtAAlpha;
            }
            this.b0 = b0 / a0;
            this.b1 = b1 / a0;
            this.b2 = b2 / a0;
            this.a1 = a1 / a0;
            this.a2 = a2 / a0;
        }

        float process(float input) {
            double x = input;
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x;
            y2 = y1;
            y1 = y;
            return (float) y;
        }
    }
}
