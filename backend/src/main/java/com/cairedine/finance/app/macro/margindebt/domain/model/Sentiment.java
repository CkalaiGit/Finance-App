package com.cairedine.finance.app.macro.margindebt.domain.model;

/**
 * Lecture du z-score : un levier élevé traduit l'optimisme des investisseurs.
 */
public enum Sentiment {
    TRES_OPTIMISTE("Très optimiste"),
    OPTIMISTE("Optimiste"),
    NEUTRE("Neutre"),
    PESSIMISTE("Pessimiste"),
    TRES_PESSIMISTE("Très pessimiste");

    private final String label;

    Sentiment(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Sentiment fromZScore(double zScore) {
        if (zScore >= 2) {
            return TRES_OPTIMISTE;
        }
        if (zScore >= 1) {
            return OPTIMISTE;
        }
        if (zScore > -1) {
            return NEUTRE;
        }
        if (zScore > -2) {
            return PESSIMISTE;
        }
        return TRES_PESSIMISTE;
    }
}
