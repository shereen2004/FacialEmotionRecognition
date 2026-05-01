package com.example.facialemotionrecognition;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.telephony.SmsManager;
import android.util.Log;
import android.util.Size;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.*;

import java.util.Locale;
import java.util.concurrent.ExecutionException;

@androidx.camera.core.ExperimentalGetImage
public class CameraActivity extends AppCompatActivity {

    private static final String TAG = "CameraActivity";

    private PreviewView previewView;
    private TextView emotionText, motivationText;

    private TextToSpeech tts;
    private EmotionClassifier classifier;
    private FaceDetector detector;
    private ProcessCameraProvider cameraProvider;

    private String lastEmotion = "";
    private boolean isSpeaking = false;
    private boolean alertSent = false;

    String guardianNumber = "7305267007";

    String[] sadQuotes = {
            "You are strong. Keep going.",
            "This moment will pass. Stay positive.",
            "You are not alone. Everything will be okay.",
            "Believe in yourself. You can do it."
    };

    String[] angryQuotes = {
            "Take a deep breath. Stay calm.",
            "Relax. Everything will be alright.",
            "Control your mind. Peace begins with you.",
            "Stay calm and think clearly."
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_camera);

        previewView = findViewById(R.id.cameraPreview);
        emotionText = findViewById(R.id.emotionText);
        motivationText = findViewById(R.id.motivationText); // ✅ NEW

        classifier = new EmotionClassifier(this);

        detector = FaceDetection.getClient(
                new FaceDetectorOptions.Builder()
                        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                        .build()
        );

        // 🔊 TTS setup
        tts = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.ERROR) {
                tts.setLanguage(Locale.US);
                tts.setSpeechRate(0.9f);
                tts.setPitch(1.0f);
            }
        });

        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) {}
            @Override public void onDone(String utteranceId) { runOnUiThread(() -> isSpeaking = false); }
            @Override public void onError(String utteranceId) { runOnUiThread(() -> isSpeaking = false); }
        });

        // 📷 Camera permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 100);
        } else {
            startCamera();
        }

        // 📩 SMS permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.SEND_SMS}, 200);
        }
    }

    private void startCamera() {
        ProcessCameraProvider.getInstance(this).addListener(() -> {
            try {
                cameraProvider = ProcessCameraProvider.getInstance(this).get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setTargetResolution(new Size(1280, 720))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

                analysis.setAnalyzer(ContextCompat.getMainExecutor(this), this::processImage);

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        analysis);

            } catch (ExecutionException | InterruptedException e) {
                Log.e(TAG, "Camera error: " + e.getMessage());
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void processImage(ImageProxy imageProxy) {

        if (imageProxy.getImage() == null) {
            imageProxy.close();
            return;
        }

        InputImage image = InputImage.fromMediaImage(
                imageProxy.getImage(),
                imageProxy.getImageInfo().getRotationDegrees()
        );

        detector.process(image)
                .addOnSuccessListener(faces -> {

                    if (faces.size() > 0) {

                        Bitmap bitmap = previewView.getBitmap();
                        Face face = faces.get(0);

                        if (bitmap != null) {
                            Rect bounds = face.getBoundingBox();

                            int left = Math.max(0, bounds.left);
                            int top = Math.max(0, bounds.top);
                            int right = Math.min(bitmap.getWidth(), bounds.right);
                            int bottom = Math.min(bitmap.getHeight(), bounds.bottom);

                            if (right > left && bottom > top) {

                                Bitmap faceBitmap = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top);

                                String emotion = classifier.predict(faceBitmap);

                                runOnUiThread(() -> {

                                    emotionText.setText("Emotion: " + emotion);

                                    String message = getMotivation(emotion);
                                    motivationText.setText(message); // ✅ SHOW TEXT

                                    if (!emotion.equals(lastEmotion) && !isSpeaking) {

                                        isSpeaking = true;
                                        tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "emotion");

                                        if (emotion.equalsIgnoreCase("Sad") && !alertSent) {
                                            sendAlert("Sad");
                                            alertSent = true;
                                        }

                                        lastEmotion = emotion;
                                    }
                                });
                            }
                        }

                    } else {
                        runOnUiThread(() -> emotionText.setText("No Face Detected"));
                    }
                })
                .addOnCompleteListener(task -> imageProxy.close());
    }

    // 🎯 Motivation Logic
    private String getMotivation(String emotion) {

        switch (emotion) {

            case "Sad":
                return sadQuotes[(int)(Math.random() * sadQuotes.length)];

            case "Angry":
                return angryQuotes[(int)(Math.random() * angryQuotes.length)];

            case "Happy":
                return "Keep smiling! You are doing great.";

            case "Fear":
                return "Believe in yourself. You can overcome this.";

            case "Surprise":
                return "Life is full of surprises! Stay positive.";

            default:
                return "Stay positive and keep moving forward.";
        }
    }

    private void sendAlert(String emotion) {
        try {
            SmsManager smsManager = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                    ? getSystemService(SmsManager.class)
                    : SmsManager.getDefault();

            if (smsManager != null) {
                smsManager.sendTextMessage(
                        guardianNumber,
                        null,
                        "Alert: The person seems " + emotion + ". Please check.",
                        null,
                        null
                );
            }
        } catch (Exception e) {
            Log.e(TAG, "SMS failed: " + e.getMessage());
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.shutdown();
        }
        if (detector != null) {
            detector.close();
        }
        super.onDestroy();
    }
}