package com.sports.modules.match.vo;

public record PublishedMatchVO(Long id, String player1Name, String player2Name,
                               Integer score1, Integer score2, String winnerName, String statusName) {}
