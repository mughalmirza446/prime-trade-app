package com.primetrade.official;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class PrimeGameViewportTest {
    @Test
    public void adaptiveBoardsRespectSmallPortraitAndLandscapeViewports() {
        assertEquals(220, PrimeGameViewport.adaptiveSquareDp(320, 568, 220, 430, 400));
        assertEquals(240, PrimeGameViewport.adaptiveSquareDp(360, 640, 220, 430, 400));
        assertEquals(283, PrimeGameViewport.adaptiveSquareDp(411, 683, 220, 430, 400));
        assertEquals(430, PrimeGameViewport.adaptiveSquareDp(480, 900, 220, 430, 400));
        assertEquals(220, PrimeGameViewport.adaptiveSquareDp(800, 360, 220, 430, 400));
    }

    @Test
    public void snakeDirectionPadUsesAccessibleCompactTouchTargets() {
        assertEquals(44, PrimeSnakeGameView.calculatePadButtonHeightDp(393, 659));
        assertEquals(44, PrimeSnakeGameView.calculatePadButtonHeightDp(320, 640));
        assertEquals(52, PrimeSnakeGameView.calculatePadButtonHeightDp(360, 720));
        assertEquals(56, PrimeSnakeGameView.calculatePadButtonHeightDp(411, 800));
    }

    @Test
    public void adaptiveBoardsStayWithinConfiguredMinimumAndMaximum() {
        for (int width = 280; width <= 900; width += 20) {
            for (int height = 320; height <= 1000; height += 20) {
                int result = PrimeGameViewport.adaptiveSquareDp(width, height, 220, 430, 400);
                assertEquals(true, result >= 220 && result <= 430);
            }
        }
    }
}
