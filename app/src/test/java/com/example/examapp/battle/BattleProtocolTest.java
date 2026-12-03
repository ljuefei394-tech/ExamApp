package com.example.examapp.battle;

import com.example.examapp.utils.Constants;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class BattleProtocolTest {
    @Test public void firstQuestionAndSessionSurviveRoundTrip() {
        MessageProtocol.StartGameData start = new MessageProtocol.StartGameData();
        start.setQuestionIds(Arrays.asList(14, 3));
        start.firstQuestion = new MessageProtocol.QuestionData();
        start.firstQuestion.setQuestionId(14);
        start.firstQuestion.setOptions(Arrays.asList("A", "B"));
        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(
                MessageProtocol.MessageType.START_GAME, "room", "host-session", start);
        message.setTarget("guest-session");
        MessageProtocol.GameMessage decoded = MessageProtocol.GameMessage.fromJson(message.toJson());
        assertEquals("guest-session", decoded.getTarget());
        assertEquals("host-session", decoded.getSender());
        MessageProtocol.StartGameData data = (MessageProtocol.StartGameData) decoded.getData();
        assertEquals(data.getQuestionIds().get(0).intValue(), data.firstQuestion.getQuestionId());
        assertEquals(Arrays.asList("A", "B"), data.firstQuestion.getOptions());
    }

    @Test public void equalScoresUseBothPlayersAccumulatedTime() {
        ScoringEngine.PlayerScore host = new ScoringEngine.PlayerScore();
        ScoringEngine.PlayerScore guest = new ScoringEngine.PlayerScore();
        host.recordAnswer(false, 4000, 10000);
        guest.recordAnswer(false, 10000, 10000);
        assertEquals("player1", ScoringEngine.determineWinner(host, guest));
        host.recordAnswer(false, 8000, 10000);
        guest.recordAnswer(false, 2000, 10000);
        assertEquals("draw", ScoringEngine.determineWinner(host, guest));
    }

    @Test public void multiChoicePreservesCommasInsideOptionLabels() {
        List<String> options = Arrays.asList("a,b", "c", "d");
        assertTrue(ScoringEngine.checkAnswer("0,2", "d，a,b", Constants.TYPE_MULTI_CHOICE, options));
        assertFalse(ScoringEngine.checkAnswer("0,1", "d，a,b", Constants.TYPE_MULTI_CHOICE, options));
    }
}
