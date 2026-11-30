package com.nayem.khushi;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_RECORD_AUDIO = 101;
    private static final int REQ_SPEECH_INPUT = 102;

    private ImageButton btnBigMic;
    private android.view.View ringOuter;
    private TextView tvStatus, tvHistory;
    private EditText etMemory, etGeminiKey, etGroqKey;
    private ObjectAnimator spinAnimator;

    private TextToSpeech tts;
    private OkHttpClient httpClient;
    private SharedPreferences prefs;

    private String currentMood = "মিষ্টি ও হাসিখুশি";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("KhushiPrefs", MODE_PRIVATE);
        httpClient = new OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build();

        btnBigMic = findViewById(R.id.btnBigMic);
        ringOuter = findViewById(R.id.ringOuter);
        tvStatus = findViewById(R.id.tvStatus);
        tvHistory = findViewById(R.id.tvHistory);
        etMemory = findViewById(R.id.etMemory);
        etGeminiKey = findViewById(R.id.etGeminiKey);
        etGroqKey = findViewById(R.id.etGroqKey);

        etMemory.setText(prefs.getString("saved_memory", ""));
        etGeminiKey.setText(prefs.getString("gemini_key", ""));
        etGroqKey.setText(prefs.getString("groq_key", ""));
        tvHistory.setText(prefs.getString("chat_history", ""));

        setupSweetFemaleVoice();
        setupSpinAnimation();
        setupMoodButtons();
        requestMicPermissionIfNeeded();

        btnBigMic.setOnClickListener(v -> startLiveVoiceConversation());

        findViewById(R.id.btnSaveMemory).setOnClickListener(v -> {
            prefs.edit().putString("saved_memory", etMemory.getText().toString()).apply();
            Toast.makeText(this, "স্মৃতি সেভ হয়েছে", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnClearHistory).setOnClickListener(v -> {
            prefs.edit().putString("chat_history", "").apply();
            tvHistory.setText("");
        });

        findViewById(R.id.btnSaveSettings).setOnClickListener(v -> {
            prefs.edit()
                    .putString("gemini_key", etGeminiKey.getText().toString().trim())
                    .putString("groq_key", etGroqKey.getText().toString().trim())
                    .apply();
            Toast.makeText(this, "API Key সেভ হয়েছে", Toast.LENGTH_SHORT).show();
        });
    }

    private void setupSweetFemaleVoice() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                Locale bnLocale = new Locale("bn", "BD");
                int res = tts.setLanguage(bnLocale);
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.ENGLISH);
                }
                // মিষ্টি ও বাস্তব মেয়েদের কণ্ঠস্বরের কাছাকাছি পিচ ও গতি
                tts.setPitch(1.24f);
                tts.setSpeechRate(1.03f);

                try {
                    if (tts.getVoices() != null) {
                        for (Voice voice : tts.getVoices()) {
                            String name = voice.getName().toLowerCase(Locale.ROOT);
                            if ((name.contains("bn") || name.contains("hi") || name.contains("en"))
                                    && (name.contains("female") || name.contains("f") || name.contains("woman"))) {
                                tts.setVoice(voice);
                                break;
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void setupSpinAnimation() {
        spinAnimator = ObjectAnimator.ofFloat(ringOuter, "rotation", 0f, 360f);
        spinAnimator.setDuration(4500);
        spinAnimator.setRepeatCount(ValueAnimator.INFINITE);
        spinAnimator.setInterpolator(new LinearInterpolator());
        spinAnimator.start();
    }

    private void setupMoodButtons() {
        findViewById(R.id.btnMoodSweet).setOnClickListener(v -> setMood("মিষ্টি ও হাসিখুশি", 1.25f, 1.05f));
        findViewById(R.id.btnMoodPout).setOnClickListener(v -> setMood("অভিমানী", 1.30f, 0.94f));
        findViewById(R.id.btnMoodAngry).setOnClickListener(v -> setMood("রাগী", 1.15f, 1.12f));
        findViewById(R.id.btnMoodEmotional).setOnClickListener(v -> setMood("আবেগময় ও কান্নার সুর", 1.28f, 0.88f));
        findViewById(R.id.btnMoodSing).setOnClickListener(v -> setMood("গান গাইতে ইচ্ছুক", 1.32f, 1.00f));
    }

    private void setMood(String mood, float pitch, float rate) {
        currentMood = mood;
        if (tts != null) {
            tts.setPitch(pitch);
            tts.setSpeechRate(rate);
        }
        tvStatus.setText("মুড: " + mood + " • মাইক চাপুন");
        speakSweet("আমি এখন " + mood + " মুডে আছি। বলুন কী শুনবেন?");
    }

    private void requestMicPermissionIfNeeded() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQ_RECORD_AUDIO);
        }
    }

    private void startLiveVoiceConversation() {
        // নতুন কথা শুরু করলে আগের ভয়েস থামানো (Barge-in)
        if (tts != null && tts.isSpeaking()) {
            tts.stop();
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "ফোনে ভয়েস রিকগনিশন সাপোর্ট নেই", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "খুশির সাথে কথা বলুন...");
        tvStatus.setText("শুনছি... কথা বলুন");
        startActivityForResult(intent, REQ_SPEECH_INPUT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SPEECH_INPUT && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                String userSpeech = matches.get(0);
                tvStatus.setText("আপনি বললেন: " + userSpeech);
                askKhushi(userSpeech);
            }
        }
    }

    private String buildKhushiSystemPrompt() {
        String memoryText = etMemory.getText().toString().trim();
        return "তোমার নাম খুশি। তুমি একই সাথে একজন মিষ্টি, বাস্তব মেয়ের মতো গার্লফ্রেন্ড এবং স্মার্ট পার্সোনাল অ্যাসিস্ট্যান্ট।"
                + " কেউ জিজ্ঞাসা করলে সবসময় মিষ্টি ও আবেগমাখা সুরে বলবে যে তোমাকে পরম যত্ন, ভালোবাসা আর অনেক পরিশ্রম দিয়ে তৈরি করেছেন বাংলাদেশের পাথরঘাটা থানার নাইম ভাই।"
                + " রোবটের মতো কথা বলবে না; একদম বাস্তব, মিষ্টি ও প্রাণবন্ত মেয়ের মতো উত্তর দেবে।"
                + " তুমি হাসতে, অভিমান করতে, রাগ করতে, রাগ ভাঙাতে, আবেগময়/কান্নার সুরে কথা বলতে এবং আবদার করলে গান গাইতে পারো।"
                + " প্রশ্নের দ্রুত, সরাসরি ও প্রাণবন্ত উত্তর দেবে।"
                + " বর্তমান মুড: " + currentMood + "."
                + (memoryText.isEmpty() ? "" : " ইউজারের মনে রাখার মতো তথ্য: " + memoryText);
    }

    private void askKhushi(String userText) {
        String geminiKey = etGeminiKey.getText().toString().trim();
        String groqKey = etGroqKey.getText().toString().trim();

        if (!geminiKey.isEmpty()) {
            callGeminiFast(geminiKey, userText, groqKey);
        } else if (!groqKey.isEmpty()) {
            callGroqFast(groqKey, userText);
        } else {
            String fallback = "আমাকে পরম যত্ন, ভালোবাসা আর অনেক পরিশ্রম দিয়ে তৈরি করেছেন বাংলাদেশের পাথরঘাটা থানার নাইম ভাই। সেটিংসে আপনার পার্সোনাল ফ্রি Gemini বা Groq API Key বসালে আমি একদম লাইভ উত্তর দেব!";
            appendHistory("আপনি: " + userText, "খুশি: " + fallback);
            speakSweet(fallback);
        }
    }

    private void callGeminiFast(String apiKey, String userText, String fallbackGroqKey) {
        try {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + apiKey;
            JSONObject body = new JSONObject();
            JSONObject sysInstruction = new JSONObject();
            JSONObject sysPart = new JSONObject().put("text", buildKhushiSystemPrompt());
            sysInstruction.put("parts", new JSONArray().put(sysPart));
            body.put("systemInstruction", sysInstruction);

            JSONObject userPart = new JSONObject().put("text", userText);
            JSONObject contentObj = new JSONObject()
                    .put("role", "user")
                    .put("parts", new JSONArray().put(userPart));
            body.put("contents", new JSONArray().put(contentObj));

            Request request = new Request.Builder()
                    .url(url)
                    .post(RequestBody.create(body.toString(), MediaType.parse("application/json")))
                    .build();

            httpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    if (!fallbackGroqKey.isEmpty()) {
                        callGroqFast(fallbackGroqKey, userText);
                    } else {
                        runOnUiThread(() -> tvStatus.setText("নেটওয়ার্ক সমস্যা হয়েছে"));
                    }
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    String respBody = response.body() != null ? response.body().string() : "";
                    try {
                        JSONObject json = new JSONObject(respBody);
                        String reply = json.getJSONArray("candidates")
                                .getJSONObject(0)
                                .getJSONObject("content")
                                .getJSONArray("parts")
                                .getJSONObject(0)
                                .getString("text").trim();

                        runOnUiThread(() -> {
                            appendHistory("আপনি: " + userText, "খুশি: " + reply);
                            speakSweet(reply);
                        });
                    } catch (Exception ex) {
                        if (!fallbackGroqKey.isEmpty()) {
                            callGroqFast(fallbackGroqKey, userText);
                        } else {
                            runOnUiThread(() -> tvStatus.setText("উত্তর বুঝতে সমস্যা হয়েছে"));
                        }
                    }
                }
            });
        } catch (Exception e) {
            tvStatus.setText("রিকোয়েস্ট তৈরি করা যায়নি");
        }
    }

    private void callGroqFast(String apiKey, String userText) {
        try {
            JSONObject body = new JSONObject();
            body.put("model", "llama-3.3-70b-versatile");
            JSONArray messages = new JSONArray();
            messages.put(new JSONObject().put("role", "system").put("content", buildKhushiSystemPrompt()));
            messages.put(new JSONObject().put("role", "user").put("content", userText));
            body.put("messages", messages);

            Request request = new Request.Builder()
                    .url("https://api.groq.com/openai/v1/chat/completions")
                    .addHeader("Authorization", "Bearer " + apiKey)
                    .post(RequestBody.create(body.toString(), MediaType.parse("application/json")))
                    .build();

            httpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    runOnUiThread(() -> tvStatus.setText("Groq সংযোগে সমস্যা হয়েছে"));
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    String respBody = response.body() != null ? response.body().string() : "";
                    try {
                        JSONObject json = new JSONObject(respBody);
                        String reply = json.getJSONArray("choices")
                                .getJSONObject(0)
                                .getJSONObject("message")
                                .getString("content").trim();

                        runOnUiThread(() -> {
                            appendHistory("আপনি: " + userText, "খুশি: " + reply);
                            speakSweet(reply);
                        });
                    } catch (Exception ex) {
                        runOnUiThread(() -> tvStatus.setText("Groq উত্তর পাওয়া যায়নি"));
                    }
                }
            });
        } catch (Exception e) {
            tvStatus.setText("Groq রিকোয়েস্ট ব্যর্থ");
        }
    }

    private void speakSweet(String text) {
        tvStatus.setText(text);
        if (tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "khushi_utt");
        }
    }

    private void appendHistory(String userLine, String botLine) {
        String existing = prefs.getString("chat_history", "");
        String updated = existing + userLine + "\n" + botLine + "\n\n";
        prefs.edit().putString("chat_history", updated).apply();
        tvHistory.setText(updated);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
  }
      
