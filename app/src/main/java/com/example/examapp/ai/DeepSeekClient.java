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

/**
 * DeepSeek 接口的统一调用入口，负责读取密钥、发送请求并解析问答、判分和题库整理结果。
 * 网络请求在工作线程执行，成功和失败均回调到主线程；页面管理自身忙碌状态和生命周期。
 */
public class DeepSeekClient {
    public interface Callback<T> {
        /** 在调用成功时接收解析后的回复、评分或导入数据。 */
        void onSuccess(T result);
        /** 在配置、网络或解析失败时接收可显示的错误消息。 */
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

    /** 限制构造，避免每次请求新建线程池和主线程回调器。 */
    private DeepSeekClient() {
    }

    /** 获取进程内共用的 DeepSeek 客户端实例。 */
    public static synchronized DeepSeekClient getInstance() {
        if (instance == null) {
            instance = new DeepSeekClient();
        }
        return instance;
    }

    /** 保存当前用户填写的 DeepSeek API Key。 */
    public static void saveApiKey(Context context, String apiKey) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        preferences.edit().putString(KEY_API_KEY, apiKey == null ? "" : apiKey.trim()).apply();
    }

    /** 移除本机已保存的 DeepSeek API Key。 */
    public static void clearApiKey(Context context) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        preferences.edit().remove(KEY_API_KEY).apply();
    }

    /** 读取已保存的密钥，供设置状态和请求授权使用。 */
    public static String getApiKey(Context context) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return preferences.getString(KEY_API_KEY, "");
    }

    /** 判断当前是否有可用于请求的非空密钥。 */
    public static boolean hasApiKey(Context context) {
        String apiKey = getApiKey(context);
        return apiKey != null && !apiKey.trim().isEmpty();
    }

    /** 读取每次请求可携带的历史消息条数。 */
    public static int getHistoryLimit(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_HISTORY_LIMIT, DEFAULT_HISTORY_LIMIT);
    }

    /** 保存本机的历史消息条数配置。 */
    public static void saveHistoryLimit(Context context, int limit) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putInt(KEY_HISTORY_LIMIT, limit).apply();
    }

    /** 后台向 DeepSeek 提交评分请求，解析客观题评分后返回主线程。 */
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

    /** 按配置截取历史并发出问答请求，返回助手文本。 */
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

    /** 使用题库整理专用的输出额度和超时。返回内容交给本地 JSON 解析器校验。 */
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

    /** 使用默认的输出限制和超时发送聊天请求。 */
    private String requestChat(Context context, JSONArray messages, boolean jsonMode) throws Exception {
        return requestChat(context, messages, jsonMode, jsonMode ? 800 : 1200, TIMEOUT_MS);
    }

    /**
     * 按指定超时和输出额度发送聊天请求，并读取模型的回复正文。
     * HTTP 错误转换成可供页面使用的异常信息，连接在结束时释放。
     */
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

        // 组装消息和模型参数，结构化任务才要求以 JSON 对象回复。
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

        // 按 HTTP 状态读取正常回复或错误正文。
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
        String response = readAll(stream);
        connection.disconnect();

        if (code < 200 || code >= 300) {
            throw new Exception(parseErrorMessage(code, response));
        }

        // 从接口返回的首个回答中提取消息正文，缺少有效结构时报告错误。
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

    /** 从模型 JSON 中构造分数、判定、分析和建议。 */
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

    /** 提取模型回复中的 JSON 对象，兼容带其他包装文字的输出。 */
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

    /** 将 HTTP 状态及服务错误正文转换为界面可显示的消息。 */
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

    /** 读取请求响应流为文本，供 JSON 或错误解析使用。 */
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

    /** 在主线程调用成功回调，以便页面更新显示。 */
    private <T> void postSuccess(Callback<T> callback, T result) {
        mainHandler.post(() -> callback.onSuccess(result));
    }

    /** 在主线程调用失败回调，以便页面恢复操作。 */
    private <T> void postError(Callback<T> callback, String message) {
        String safeMessage = message == null || message.trim().isEmpty() ? "请求失败，请稍后重试" : message;
        mainHandler.post(() -> callback.onError(safeMessage));
    }
}
