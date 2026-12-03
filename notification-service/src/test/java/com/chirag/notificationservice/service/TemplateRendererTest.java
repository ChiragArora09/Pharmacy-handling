package com.chirag.notificationservice.service;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TemplateRendererTest {

    @Test
    void replacesEveryPlaceholder_includingRepeats_andSpacesInsideTheBraces() {
        String out = TemplateRenderer.render("Namaste {{firstName}}, {{ medication }} for {{firstName}}.",
                Map.of("firstName", "Rohan", "medication", "Dolo 650"));

        assertThat(out).isEqualTo("Namaste Rohan, Dolo 650 for Rohan.");
    }

    @Test
    void aMissingOrNullValueBecomesEmptyText_neverTheRawPlaceholder() {
        java.util.HashMap<String, String> values = new java.util.HashMap<>();
        values.put("pharmacyPhone", null);

        assertThat(TemplateRenderer.render("Call {{pharmacyPhone}}{{reason}}.", values)).isEqualTo("Call .");
    }

    @Test
    void valuesWithDollarSignsAndBackslashesAreKeptAsTyped() {
        assertThat(TemplateRenderer.render("{{x}}", Map.of("x", "Rs $5 \\ off"))).isEqualTo("Rs $5 \\ off");
    }

    @Test
    void aNullTemplateGivesEmptyText() {
        assertThat(TemplateRenderer.render(null, Map.of())).isEmpty();
    }
}
