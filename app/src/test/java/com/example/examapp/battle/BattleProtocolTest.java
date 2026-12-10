package com.example.examapp.battle;

import com.example.examapp.utils.Constants;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class BattleProtocolTest {
    /** 验证开局消息经过 JSON 往返后仍保留首题与发送会话。 */
    @Test public void firstQuestionAndSessionSurviveRoundTrip() {
        MessageProtocol.StartGameData start = new MessageProtocol.StartGameData();
        start.setQuestionIds(Arrays.asList(14, 3));
        start.firstQuestion = new MessageProtocol.QuestionData();
        start.firstQuestion.setQuestionId(14);
        start.firstQuestion.setOptions(Arrays.asList("A", "B"));
        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(
                MessageProtocol.MessageType.START_GAME, "room", "host-session", start);
        message.setTarget("guest-session");
        message.setRoundNumber(2);
        MessageProtocol.GameMessage decoded = MessageProtocol.GameMessage.fromJson(message.toJson());
        assertEquals("guest-session", decoded.getTarget());
        assertEquals("host-session", decoded.getSender());
        assertTrue(decoded.isForRound(2));
        assertFalse(decoded.isForRound(1));
        MessageProtocol.StartGameData data = (MessageProtocol.StartGameData) decoded.getData();
        assertEquals(data.getQuestionIds().get(0).intValue(), data.firstQuestion.getQuestionId());
        assertEquals(Arrays.asList("A", "B"), data.firstQuestion.getOptions());
    }

    /** 验证即使耗时不同，总分相同也判定为平局。 */
    @Test public void equalScoresAreDrawsEvenWithDifferentTimes() {
        ScoringEngine.PlayerScore host = new ScoringEngine.PlayerScore();
        ScoringEngine.PlayerScore guest = new ScoringEngine.PlayerScore();
        host.recordAnswer(false, 4000, 10000);
        guest.recordAnswer(false, 10000, 10000);
        assertEquals("draw", ScoringEngine.determineWinner(host, guest));
        host.recordAnswer(true, 4001, 10000);
        guest.recordAnswer(true, 4100, 10000);
        assertTrue(host.totalScore > 0);
        assertNotEquals(host.totalTimeCost, guest.totalTimeCost);
        assertEquals("draw", ScoringEngine.determineWinner(host, guest));
    }

    /** 验证上一局迟到的消息无法匹配下一局。 */
    @Test public void lateRoundMessagesDoNotMatchTheNextRound() {
        for (MessageProtocol.MessageType type : Arrays.asList(
                MessageProtocol.MessageType.NEXT_QUESTION, MessageProtocol.MessageType.SUBMIT_ANSWER,
                MessageProtocol.MessageType.ANSWER_RESULT, MessageProtocol.MessageType.GAME_OVER,
                MessageProtocol.MessageType.GAME_OVER_ACK)) {
            assertTrue(type.usesRound());
            MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(type, "room", "player", null);
            message.setRoundNumber(1);
            MessageProtocol.GameMessage decoded = MessageProtocol.GameMessage.fromJson(message.toJson());
            assertTrue(decoded.isForRound(1));
            assertFalse(decoded.isForRound(2));
        }
    }

    /** 验证多选判题支持选项文本自带逗号。 */
    @Test public void multiChoicePreservesCommasInsideOptionLabels() {
        List<String> options = Arrays.asList("a,b", "c", "d");
        assertTrue(ScoringEngine.checkAnswer("0,2", "d，a,b", Constants.TYPE_MULTI_CHOICE, options));
        assertFalse(ScoringEngine.checkAnswer("0,1", "d，a,b", Constants.TYPE_MULTI_CHOICE, options));
    }
}
