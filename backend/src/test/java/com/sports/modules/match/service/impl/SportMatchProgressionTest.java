package com.sports.modules.match.service.impl;

import com.sports.modules.match.entity.SportMatch;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SportMatchProgressionTest {

    @Test
    void advancesWinnersAndByesFromAnOddFirstRound() {
        List<Long> entrants = List.of(1L, 2L, 3L, 4L, 5L);
        // 五个签位只安排了上半区的一场 1 vs 2，其余三人首轮轮空。
        List<SportMatch> previous = List.of(match(1L, 2L, 1L));

        assertEquals(List.of(1L, 3L, 4L, 5L), SportMatchServiceImpl.advancingEntrants(entrants, previous));
    }

    @Test
    void completePowerOfTwoRoundHasNoExtraByes() {
        List<Long> entrants = List.of(1L, 2L, 3L, 4L);
        List<SportMatch> previous = List.of(match(1L, 2L, 1L), match(3L, 4L, 3L));

        assertEquals(List.of(1L, 3L), SportMatchServiceImpl.advancingEntrants(entrants, previous));
    }

    @Test
    void aSevenEntrantBracketAdvancesFourPlayers() {
        List<Long> entrants = List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L);
        List<SportMatch> previous = List.of(
                match(1L, 2L, 1L), match(3L, 4L, 3L), match(5L, 6L, 5L));

        assertEquals(List.of(1L, 3L, 5L, 7L), SportMatchServiceImpl.advancingEntrants(entrants, previous));
    }

    private SportMatch match(Long player1, Long player2, Long winner) {
        SportMatch match = new SportMatch();
        match.setPlayer1Id(player1);
        match.setPlayer2Id(player2);
        match.setWinnerId(winner);
        return match;
    }
}
