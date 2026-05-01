package com.example.facialemotionrecognition;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.util.Log;

import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;

public class EmotionClassifier {

    private static final String TAG = "EmotionClassifier";

    private Interpreter interpreter;

    // ✅ 7 Emotion Labels
    private final String[] emotions = {
            "Angry",
            "Disgust",
            "Fear",
            "Happy",
            "Sad",
            "Surprise",
            "Neutral"
    };

    // 🔥 Load Model
    public EmotionClassifier(Context context) {
        try {
            ByteBuffer model = loadModelFile(context, "emotion_model.tflite");
            interpreter = new Interpreter(model);
            Log.e(TAG, "Model loaded successfully");
        } catch (Exception e) {
            Log.e(TAG, "Model loading failed: " + e.getMessage());
        }
    }

    // 🔥 Load file from assets
    private ByteBuffer loadModelFile(Context context, String filename) throws IOException {

        AssetFileDescriptor fileDescriptor = context.getAssets().openFd(filename);
        FileInputStream inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());

        FileChannel fileChannel = inputStream.getChannel();

        long startOffset = fileDescriptor.getStartOffset();
        long declaredLength = fileDescriptor.getLength();

        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength);
    }

    // 🔥 Prediction Method
    public String predict(Bitmap faceBitmap) {

        if (interpreter == null) return "Model not loaded";

        try {

            int[] inputShape = interpreter.getInputTensor(0).shape();

            int height = inputShape[1];
            int width = inputShape[2];
            int channels = inputShape[3];

            Bitmap scaledBitmap = Bitmap.createScaledBitmap(faceBitmap, width, height, true);

            ByteBuffer input = ByteBuffer.allocateDirect(1 * width * height * channels * 4);
            input.order(ByteOrder.nativeOrder());

            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {

                    int pixel = scaledBitmap.getPixel(x, y);

                    if (channels == 1) {
                        float gray = (((pixel >> 16) & 0xFF) +
                                ((pixel >> 8) & 0xFF) +
                                (pixel & 0xFF)) / 3.0f / 255.0f;
                        input.putFloat(gray);

                    } else {
                        input.putFloat(((pixel >> 16) & 0xFF) / 255.0f);
                        input.putFloat(((pixel >> 8) & 0xFF) / 255.0f);
                        input.putFloat((pixel & 0xFF) / 255.0f);
                    }
                }
            }

            float[][] output = new float[1][7];
            interpreter.run(input, output);

            int maxIdx = 0;
            float maxVal = output[0][0];

            for (int i = 1; i < 7; i++) {
                if (output[0][i] > maxVal) {
                    maxVal = output[0][i];
                    maxIdx = i;
                }
            }

            return emotions[maxIdx];

        } catch (Exception e) {
            Log.e(TAG, "Prediction error FULL: ", e);
            return "Error";
        }
    }
}