package com.example.examapp.model;

import com.example.examapp.utils.Constants;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class BattleHistoryRecordTest {

    /** 创建包含明确座位、结果和分数的历史记录，用于对照计算。 */
    private static BattleHistoryRecord makeRecord(long id, int p1Id, int p2Id, String p1Name, String p2Name,
                                                  Integer winnerId, int p1Score, int p2Score,
                                                  double p1Acc, double p2Acc) {
        BattleHistoryRecord r = new BattleHistoryRecord();
        r.setId(id);
        r.setRoomId("ABCD");
        r.setPlayer1Id(p1Id);
        r.setPlayer2Id(p2Id);
        r.setPlayer1Name(p1Name);
        r.setPlayer2Name(p2Name);
        r.setWinnerId(winnerId);
        r.setPlayer1Score(p1Score);
        r.setPlayer2Score(p2Score);
        r.setPlayer1Accuracy(p1Acc);
        r.setPlayer2Accuracy(p2Acc);
        r.setStartTime(1700000000000L);
        r.setEndTime(1700000045000L);
        r.setTotalQuestions(10);
        return r;
    }

    /** 验证同一场对战在房主和客方视角下得到正确的角色及胜负。 */
    @Test
    public void outcomeAndPerspectiveForHostAndGuest() {
        int localUserId = 1;
        int remoteSeat = -1;

        BattleHistoryRecord hostWin = makeRecord(1, localUserId, remoteSeat, "Alice", "Bob",
                localUserId, 240, 120, 80.0, 50.0);
        assertEquals(BattleHistoryRecord.Outcome.WIN, hostWin.getOutcomeForUser(localUserId));
        assertEquals("胜利", hostWin.getResultBadgeText(localUserId));
        assertEquals("房主", hostWin.getRoleLabel(localUserId));
        assertEquals("Alice", hostWin.getMyName(localUserId));
        assertEquals("Bob", hostWin.getOpponentName(localUserId));
        assertEquals(240, hostWin.getMyScore(localUserId));
        assertEquals(120, hostWin.getOpponentScore(localUserId));
        assertEquals(80.0, hostWin.getMyAccuracy(localUserId), 0.01);

        BattleHistoryRecord hostLoss = makeRecord(2, localUserId, remoteSeat, "Alice", "Bob",
                remoteSeat, 100, 220, 40.0, 90.0);
        assertEquals(BattleHistoryRecord.Outcome.LOSS, hostLoss.getOutcomeForUser(localUserId));
        assertEquals("惜败", hostLoss.getResultBadgeText(localUserId));

        BattleHistoryRecord guestWin = makeRecord(3, remoteSeat, localUserId, "HostUser", "GuestMe",
                localUserId, 110, 260, 50.0, 100.0);
        assertEquals(BattleHistoryRecord.Outcome.WIN, guestWin.getOutcomeForUser(localUserId));
        assertEquals("客方", guestWin.getRoleLabel(localUserId));
        assertEquals("GuestMe", guestWin.getMyName(localUserId));
        assertEquals("HostUser", guestWin.getOpponentName(localUserId));
        assertEquals(260, guestWin.getMyScore(localUserId));
        assertEquals(110, guestWin.getOpponentScore(localUserId));
        assertEquals(100.0, guestWin.getMyAccuracy(localUserId), 0.01);

        BattleHistoryRecord guestLoss = makeRecord(4, remoteSeat, localUserId, "HostUser", "GuestMe",
                remoteSeat, 300, 150, 100.0, 60.0);
        assertEquals(BattleHistoryRecord.Outcome.LOSS, guestLoss.getOutcomeForUser(localUserId));

        BattleHistoryRecord draw = makeRecord(5, localUserId, remoteSeat, "Alice", "Bob",
                0, 200, 200, 80.0, 80.0);
        assertEquals(BattleHistoryRecord.Outcome.DRAW, draw.getOutcomeForUser(localUserId));
        assertEquals("平局", draw.getResultBadgeText(localUserId));

        BattleHistoryRecord unsettled = makeRecord(6, localUserId, remoteSeat, "Alice", "Bob",
                null, 0, 0, 0.0, 0.0);
        assertEquals(BattleHistoryRecord.Outcome.UNSETTLED, unsettled.getOutcomeForUser(localUserId));
        assertEquals("未结算", unsettled.getResultBadgeText(localUserId));

        BattleHistoryRecord legacyAmbiguous = makeRecord(7, 1, 1, "P1", "P2",
                1, 120, 200, 50.0, 80.0);
        assertTrue(legacyAmbiguous.isAmbiguousLegacyIds());
        assertEquals(BattleHistoryRecord.Outcome.UNKNOWN, legacyAmbiguous.getOutcomeForUser(1));
        assertEquals("无法区分", legacyAmbiguous.getResultBadgeText(1));
        assertEquals("", legacyAmbiguous.getRoleLabel(1));
    }

    /** 验证未结算对战不会计入胜率统计，筛选按结果工作。 */
    @Test
    public void statsAndFilteringIgnoreUnsettledInWinRate() {
        int uid = 1;
        List<BattleHistoryRecord> records = Arrays.asList(
                makeRecord(1, uid, -1, "Me", "Opp1", uid, 240, 120, 80.0, 40.0),
                makeRecord(2, -1, uid, "Opp2", "Me", 0, 200, 200, 60.0, 60.0),
                makeRecord(3, uid, -1, "Me", "Opp3", -1, 100, 280, 40.0, 90.0),
                makeRecord(4, uid, -1, "Me", "Opp4", null, 999, 0, 100.0, 0.0)
        );

        BattleHistoryRecord.SummaryStats stats = BattleHistoryRecord.computeStats(records, uid);
        assertEquals(4, stats.totalMatches);
        assertEquals(3, stats.settledMatches);
        assertEquals(1, stats.winCount);
        assertEquals(1, stats.drawCount);
        assertEquals(1, stats.lossCount);
        assertEquals(240, stats.bestScore);
        assertEquals(100.0 / 3.0, stats.winRate, 0.01);
        assertEquals(60.0, stats.avgAccuracy, 0.01);

        assertEquals(4, BattleHistoryRecord.filterRecords(records, uid, BattleHistoryRecord.Filter.ALL).size());
        assertEquals(1, BattleHistoryRecord.filterRecords(records, uid, BattleHistoryRecord.Filter.WIN).size());
        assertEquals(1, BattleHistoryRecord.filterRecords(records, uid, BattleHistoryRecord.Filter.DRAW).size());
        assertEquals(1, BattleHistoryRecord.filterRecords(records, uid, BattleHistoryRecord.Filter.LOSS).size());

        BattleHistoryRecord.SummaryStats emptyStats = BattleHistoryRecord.computeStats(Collections.emptyList(), uid);
        assertEquals(0, emptyStats.totalMatches);
        assertEquals(0, emptyStats.bestScore);
        assertEquals(0.0, emptyStats.winRate, 0.01);
    }

    /** 验证逐题答案展示和耗时格式化对输入的处理。 */
    @Test
    public void detailAnswerAndDurationFormatting() {
        List<String> options = Arrays.asList("选项A", "选项B,含逗号", "选项C");

        assertEquals("未作答", BattleDetailItem.formatSelectedAnswer("", Constants.TYPE_SINGLE_CHOICE, options));
        assertEquals("未作答", BattleDetailItem.formatSelectedAnswer(null, Constants.TYPE_MULTI_CHOICE, options));
        assertEquals("选项A、选项C", BattleDetailItem.formatSelectedAnswer("0,2", Constants.TYPE_MULTI_CHOICE, options));
        assertEquals("选项A,选项C", BattleDetailItem.formatSelectedAnswer("选项A,选项C", Constants.TYPE_MULTI_CHOICE, options));
        assertEquals("正确", BattleDetailItem.formatSelectedAnswer("正确", Constants.TYPE_TRUE_FALSE, Arrays.asList("正确", "错误")));
        assertEquals("99", BattleDetailItem.formatSelectedAnswer("99", Constants.TYPE_MULTI_CHOICE, options));

        assertEquals("2.4秒", BattleDetailItem.formatTimeCost(2350));
        assertEquals("0.0秒", BattleDetailItem.formatTimeCost(-100));

        assertEquals("", BattleHistoryRecord.formatDuration(-1));
        assertEquals("45秒", BattleHistoryRecord.formatDuration(45));
        assertEquals("1分15秒", BattleHistoryRecord.formatDuration(75));
    }
}
