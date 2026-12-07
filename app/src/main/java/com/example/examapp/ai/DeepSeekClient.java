package com.example.examapp.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.example.examapp.importer.ImportParseResult;
import com.example.examapp.importer.QuestionImportParser;
import com.example.examapp.model.AiMessage;
import com.example.examapp.model.AiScoreResult;
import com.example.examapp.model.Question;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DeepSeekClient {
    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String message);
    }

    public static final String PREFS_NAME = "deepseek_settings";
    public static final String KEY_API_KEY = "deepseek_api_key";
    private static final String KEY_HISTORY_LIMIT = "history_message_limit";
    private static final int DEFAULT_HISTORY_LIMIT = 25;

    private static final String BASE_URL = "https://api.deepseek.com";
    private static final String CHAT_COMPLETIONS_PATH = "/chat/completions";
    private static final String DEFAULT_MODEL = "deepseek-v4-flash";
    private static final int TIMEOUT_MS = 30000;
    private static final int IMPORT_TIMEOUT_MS = 60000;
    private static final int IMPORT_MAX_TOKENS = 4096;

    private static DeepSeekClient instance;

    private final ExecutorService executorService = Executors.newCachedThreadPool();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private DeepSeekClient() {
    }

    public static synchronized DeepSeekClient getInstance() {
        if (instance == null) {
            instance = new DeepSeekClient();
        }
        return instance;
    }

    public static void saveApiKey(Context context, String apiKey) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        preferences.edit().putString(KEY_API_KEY, apiKey == null ? "" : apiKey.trim()).apply();
    }

    public static void clearApiKey(Context context) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        preferences.edit().remove(KEY_API_KEY).apply();
    }

    public static String getApiKey(Context context) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return preferences.getString(KEY_API_KEY, "");
    }

    public static boolean hasApiKey(Context context) {
        String apiKey = getApiKey(context);
        return apiKey != null && !apiKey.trim().isEmpty();
    }

    public static int getHistoryLimit(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_HISTORY_LIMIT, DEFAULT_HISTORY_LIMIT);
    }

    public static void saveHistoryLimit(Context context, int limit) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putInt(KEY_HISTORY_LIMIT, limit).apply();
    }

    public void scoreQuestion(Context context, Question question, String userAnswer, Callback<AiScoreResult> callback) {
        if (!hasApiKey(context)) {
            postError(callback, "未配置 DeepSeek API Key");
            return;
        }
        executorService.execute(() -> {
            try {
                String content = requestChat(context, AiPromptBuilder.buildScoreMessages(question, userAnswer), true);
                AiScoreResult result = parseScoreResult(content);
                postSuccess(callback, result);
            } catch (Exception e) {
                postError(callback, e.getMessage());
            }
        });
    }

    public void askQuestion(Context context, Question question, List<AiMessage> history,
                            String userQuestion, Callback<String> callback) {
        if (!hasApiKey(context)) {
            postError(callback, "未配置 DeepSeek API Key");
            return;
        }
        executorService.execute(() -> {
            try {
                int historyLimit = getHistoryLimit(context);
                JSONArray messages = AiPromptBuilder.buildAskMessages(question, history, userQuestion, historyLimit);
                String content = requestChat(context, messages, false);
                postSuccess(callback, content);
            } catch (Exception e) {
                postError(callback, e.getMessage());
            }
        });
    }

    public void parseQuestionsFromText(Context context, String rawText, Callback<ImportParseResult> callback) {
        if (!hasApiKey(context)) {
            postError(callback, "未配置 DeepSeek API Key");
            return;
        }
        executorService.execute(() -> {
            try {
                JSONArray messages = AiPromptBuilder.buildImportParseMessages(rawText);
                String content = requestChat(context, messages, true, IMPORT_MAX_TOKENS, IMPORT_TIMEOUT_MS);
                JSONObject json = extractJsonObject(content);
                ImportParseResult parsed = QuestionImportParser.parseJson(json.toString(), null);
                parsed.setDetectedFormat("AI");
                postSuccess(callback, parsed);
            } catch (Exception e) {
                postError(callback, e.getMessage());
            }
        });
    }

    private String requestChat(Context context, JSONArray messages, boolean jsonMode) throws Exception {
        return requestChat(context, messages, jsonMode, jsonMode ? 800 : 1200, TIMEOUT_MS);
    }

    private String requestChat(Context context, JSONArray messages, boolean jsonMode,
                               int maxTokens, int readTimeoutMs) throws Exception {
        String apiKey = getApiKey(context);
        URL url = new URL(BASE_URL + CHAT_COMPLETIONS_PATH);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(readTimeoutMs);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        connection.setRequestProperty("Authorization", "Bearer " + apiKey.trim());

        JSONObject body = new JSONObject();
        body.put("model", DEFAULT_MODEL);
        body.put("messages", messages);
        body.put("temperature", 0.2);
        body.put("max_tokens", maxTokens);

        JSONObject thinking = new JSONObject();
        thinking.put("type", "disabled");
        body.put("thinking", thinking);

        if (jsonMode) {
            JSONObject responseFormat = new JSONObject();
            responseFormat.put("type", "json_object");
            body.put("response_format", responseFormat);
        }

        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream outputStream = connection.getOutputStream()) {
            outputStream.write(payload);
        }

        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
        String response = readAll(stream);
        connection.disconnect();

        if (code < 200 || code >= 300) {
            throw new Exception(parseErrorMessage(code, response));
        }

        JSONObject responseJson = new JSONObject(response);
        JSONArray choices = responseJson.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new Exception("DeepSeek 未返回有效回答");
        }
        JSONObject message = choices.getJSONObject(0).optJSONObject("message");
        if (message == null) {
            throw new Exception("DeepSeek 返回格式异常");
        }
        return message.optString("content", "").trim();
    }

    private AiScoreResult parseScoreResult(String content) throws Exception {
        JSONObject json = extractJsonObject(content);
        AiScoreResult result = new AiScoreResult();
        result.setScore(Math.max(0, Math.min(100, json.optInt("score", 0))));
        result.setCorrect(json.optBoolean("is_correct", result.getScore() >= 60));
        result.setAnalysis(json.optString("analysis", ""));
        result.setSuggestion(json.optString("suggestion", ""));
        result.setRawContent(content);
        return result;
    }

    private JSONObject extractJsonObject(String content) throws Exception {
        String value = content == null ? "" : content.trim();
        if (value.startsWith("```")) {
            value = value.replace("```json", "").replace("```", "").trim();
        }
        int start = value.indexOf('{');
        int end = value.lastIndexOf('}');
        if (start >= 0 && end > start) {
            value = value.substring(start, end + 1);
        }
        return new JSONObject(value);
    }

    private String parseErrorMessage(int code, String response) {
        try {
            JSONObject json = new JSONObject(response);
            JSONObject error = json.optJSONObject("error");
            if (error != null) {
                String message = error.optString("message");
                if (!message.isEmpty()) {
                    return "DeepSeek 请求失败(" + code + ")：" + message;
                }
            }
        } catch (Exception ignored) {
        }
        return "DeepSeek 请求失败(" + code + ")";
    }

    private String readAll(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }

    private <T> void postSuccess(Callback<T> callback, T result) {
        mainHandler.post(() -> callback.onSuccess(result));
    }

    private <T> void postError(Callback<T> callback, String message) {
        String safeMessage = message == null || message.trim().isEmpty() ? "请求失败，请稍后重试" : message;
        mainHandler.post(() -> callback.onError(safeMessage));
    }
}
