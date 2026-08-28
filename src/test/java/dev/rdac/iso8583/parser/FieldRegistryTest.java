package dev.rdac.iso8583.parser;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class FieldRegistryTest {

    @Test
    void returnsFixedDefinitionForProcessingCode(){
        // definitionFor(3) equals new FieldDefinition.Fixed(3, "Processing code", 6)
        assertThat(FieldRegistry.definitionFor(3)).isEqualTo(new FieldDefinition.Fixed(3, "Processing code", 6));
    }

    @Test
    void returnsLlVarDefinitionForPan() {
        // definitionFor(2) equals new FieldDefinition.LlVar(2, "Primary account number",
        assertThat(FieldRegistry.definitionFor(2)).isEqualTo(new FieldDefinition.LlVar(2, "Primary account number (PAN)", 19));
    }

    @Test
    void rejectsUnknownFieldNumber() {
        // definitionFor(60) throws IllegalArgumentException, message contains "60"
        assertThatThrownBy(() -> FieldRegistry.definitionFor(60)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("60");
    }

    @Test
    void allDefinitionsSatisfyTheirInvariants() {
        // no duplicate field numbers
        var defList = FieldRegistry.definitions();
        assertThat(defList).extracting(FieldDefinition::number).doesNotHaveDuplicates();
    }
}
