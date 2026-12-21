package com.primetrade.official;

import org.junit.Test;
import java.util.Random;
import static org.junit.Assert.*;

public final class PrimeSnakeGameEngineTest {
    @Test
    public void responsiveBoardAndControlsFitDifferentPhoneSizes() {
        // Compact phones reserve enough vertical space for the entire direction pad.
        assertEquals(190, PrimeSnakeGameView.calculateBoardSizeDp(320, 640));
        assertEquals(233, PrimeSnakeGameView.calculateBoardSizeDp(411, 683));
        assertEquals(310, PrimeSnakeGameView.calculateBoardSizeDp(360, 760));
        assertEquals(386, PrimeSnakeGameView.calculateBoardSizeDp(420, 900));
        assertEquals(190, PrimeSnakeGameView.calculateBoardSizeDp(800, 360));
        assertEquals(48, PrimeSnakeGameView.calculatePadButtonHeightDp(320, 640));
        assertEquals(52, PrimeSnakeGameView.calculatePadButtonHeightDp(360, 760));
        assertEquals(56, PrimeSnakeGameView.calculatePadButtonHeightDp(420, 900));
        assertEquals(58, PrimeSnakeGameView.calculatePadButtonWidthDp(320));
        assertEquals(66, PrimeSnakeGameView.calculatePadButtonWidthDp(360));
        assertEquals(72, PrimeSnakeGameView.calculatePadButtonWidthDp(420));
    }

    @Test
    public void arcadeSkinSelectionAcceptsOnlySupportedThemes() {
        assertEquals(0, PrimeSnakeGameView.normalizeArcadeSkin(-1));
        assertEquals(0, PrimeSnakeGameView.normalizeArcadeSkin(0));
        assertEquals(1, PrimeSnakeGameView.normalizeArcadeSkin(1));
        assertEquals(2, PrimeSnakeGameView.normalizeArcadeSkin(2));
        assertEquals(3, PrimeSnakeGameView.normalizeArcadeSkin(3));
        assertEquals(4, PrimeSnakeGameView.normalizeArcadeSkin(4));
        assertEquals(0, PrimeSnakeGameView.normalizeArcadeSkin(5));
        assertEquals(0, PrimeSnakeGameView.normalizeArcadeSkin(99));
    }

    @Test
    public void snakeMovesForwardAndCannotReverseIntoItsBody() {
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(18, 18, new Random(7));

        game.turn(PrimeSnakeGameView.Direction.LEFT);
        assertEquals(PrimeSnakeGameView.Direction.RIGHT, game.direction());

        game.step();
        assertEquals(10, game.headX());
        assertEquals(9, game.headY());

        game.turn(PrimeSnakeGameView.Direction.UP);
        game.step();
        assertEquals(10, game.headX());
        assertEquals(8, game.headY());
        assertTrue("Eating food may grow the snake during the test.", game.length() >= 4);
    }

    @Test
    public void hittingBoardEdgeEndsTheGame() {
        Random fixedFoodPosition = new Random(11) {
            @Override public int nextInt(int bound) { return 0; }
        };
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(8, 8, fixedFoodPosition);

        int moves = 0;
        while (!game.isGameOver() && moves < 32) {
            game.step();
            moves++;
        }

        assertTrue("The snake must stop when it reaches a wall.", game.isGameOver());
        assertTrue(moves <= 32);
    }

    @Test
    public void acceptsOnlyOneTurnBeforeTheNextMovementTick() {
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(18, 18, new Random(23));

        game.turn(PrimeSnakeGameView.Direction.UP);
        game.turn(PrimeSnakeGameView.Direction.DOWN);
        game.turn(PrimeSnakeGameView.Direction.LEFT);
        game.step();

        assertEquals(PrimeSnakeGameView.Direction.UP, game.direction());
        assertEquals(9, game.headX());
        assertEquals(8, game.headY());

        game.turn(PrimeSnakeGameView.Direction.LEFT);
        game.step();
        assertEquals(PrimeSnakeGameView.Direction.LEFT, game.direction());
        assertEquals(8, game.headX());
        assertEquals(8, game.headY());
    }

    @Test
    public void resetStartsANewRoundWithZeroScoreAndFourSegments() {
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(18, 18, new Random(19));

        game.step();
        game.reset();

        assertEquals(0, game.score());
        assertEquals(4, game.length());
        assertFalse(game.isGameOver());
        assertEquals(PrimeSnakeGameView.Direction.RIGHT, game.direction());
    }
    @Test
    public void threeFoodsAdvanceTheStageWithoutResettingTotalScore() {
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(18, 18, new Random(31));

        for (int i = 0; i < 3; i++) {
            game.placeFoodForTest(game.headX() + 1, game.headY());
            game.step();
        }

        assertEquals(3, game.score());
        assertEquals(2, game.level());
        assertEquals(0, game.foodsThisLevel());
        assertTrue(game.consumeLevelAdvanced());
        assertFalse(game.consumeLevelAdvanced());
    }

    @Test
    public void levelSpeedIncreasesGraduallyAndHasASafeMinimum() {
        int levelOne = PrimeSnakeGameView.tickMillisForLevel(1, 175);
        int levelTen = PrimeSnakeGameView.tickMillisForLevel(10, 175);
        int levelTwenty = PrimeSnakeGameView.tickMillisForLevel(20, 175);

        assertEquals(175, levelOne);
        assertTrue(levelTen < levelOne);
        assertTrue(levelTwenty < levelTen);
        assertEquals(76, PrimeSnakeGameView.tickMillisForLevel(99, 175));
    }

    @Test
    public void twentiethLevelFinishesWithVictory() {
        PrimeSnakeGameView.GameEngine game =
                new PrimeSnakeGameView.GameEngine(18, 18, new Random(37));
        game.setLevelForTest(20, 57);
        assertEquals(20, game.level());
        assertTrue("Final maze layout should add hazards.", game.obstacles().size() > 0);

        for (int i = 0; i < 3; i++) {
            game.placeFoodForTest(game.headX() + 1, game.headY());
            game.step();
        }

        assertTrue(game.isGameOver());
        assertTrue(game.isVictory());
        assertEquals(60, game.score());
    }

}
