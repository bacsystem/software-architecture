package com.example.bank.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AggregateRootTest {

    private static final class Sample extends AggregateRoot {

        void happen(String event) {
            register(event);
        }
    }

    @Test
    void handsOverEachEventOnceAndInOrder() {
        Sample sample = new Sample();
        sample.happen("uno");
        sample.happen("dos");

        assertThat(sample.pullEvents()).containsExactly("uno", "dos");
        assertThat(sample.pullEvents()).isEmpty();
    }
}
