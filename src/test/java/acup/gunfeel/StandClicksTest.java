package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StandClicksTest {
    private static StandClicks of(float... cameTook) {
        StandClicks c = new StandClicks();
        for (int i = 0; i < cameTook.length; i += 2) c.add(cameTook[i], cameTook[i + 1]);
        return c;
    }

    @Test
    void aMissIsNotInTheMean() {
        StandClicks c = of(97F, 6.2F, 0F, 0F, 97F, 6.2F);
        assertEquals(2, c.landed());
        assertEquals(3, c.all());
        assertEquals(6.2F, c.took(), 1e-4F);
    }

    @Test
    void norIsTheBlastBehindABeamThatWentBy() {
        StandClicks c = of(97F, 6.2F, 7F, 0.47F, 97F, 6.2F);
        assertEquals(2, c.landed());
        assertEquals(6.2F, c.took(), 1e-4F);
    }

    @Test
    void aHitThatTookLessOrNothingIs() {
        assertEquals(4.29F, of(97F, 4.29F, 97F, 4.29F, 97F, 4.29F).took(), 1e-4F);
        StandClicks c = of(97F, 6.2F, 97F, 0F, 97F, 6.2F);
        assertEquals(3, c.landed());
        assertEquals(4.1333F, c.took(), 1e-3F);
    }

    @Test
    void nothingCame() {
        StandClicks c = of(0F, 0F, 0F, 0F);
        assertEquals(0, c.landed());
        assertEquals(0F, c.took());
    }
}
