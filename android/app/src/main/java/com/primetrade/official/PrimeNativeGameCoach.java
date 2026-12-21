package com.primetrade.official;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

/** Native Android client for the shared, read-only PRIME TRADE Game Coach API. */
final class PrimeNativeGameCoach {
    private static final String[] GAME_CODES = {
            "chess", "checkers", "connect", "tictactoe", "snooker", "racing",
            "snake", "tetris", "sudoku", "block", "sort", "merge", "word",
            "memory", "reflex", "mines", "lights"
    };
    private static final String[] GAME_LABELS = {
            "Chess Pro", "Checkers Pro", "Connect Four", "Tic-Tac-Toe Arena",
            "Snooker / 8-Ball Pool", "Car Racing Pro", "Prime Snake", "Tetris Pro",
            "Sudoku Pro", "Block Puzzle", "Sort Puzzle", "2048 Merge",
            "Word Connect", "Memory Match", "Tap Rush Reflex", "Minesweeper Pro", "Lights Out"
    };
    private static final String[] FOCUS_CODES = {
            "strategy", "explain", "practice", "snooker-shot", "debug"
    };
    private static final String[] FOCUS_LABELS = {
            "Strategy & next steps", "Explain a move or result",
            "Practice routine", "Snooker / pool shot advice", "Understand a game problem"
    };
    private static final int NAVY = 0xFF102B42;
    private static final int TEAL = 0xFF137F79;
    private static final int MUTED = 0xFF667B89;

    private PrimeNativeGameCoach() { }

    static void open(Activity activity, NativeWorkspaceView.RemoteAction remote) {
        if (activity == null || activity.isFinishing() || remote == null) {
            if (activity != null) Toast.makeText(activity,
                    "Game Coach is unavailable. Reconnect to PRIME TRADE and try again.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 18), dp(activity, 8), dp(activity, 18), dp(activity, 18));

        TextView intro = text(activity,
                "Ask about strategy, a move, a practice routine or a Snooker shot. The official game engine remains the authority for legal moves, ball physics, fouls and results.",
                12, MUTED, false);
        intro.setPadding(0, 0, 0, dp(activity, 14));
        content.addView(intro);

        addLabel(content, activity, "SELECT GAME");
        Spinner game = spinner(activity, GAME_LABELS);
        content.addView(game, fieldParams(activity));

        addLabel(content, activity, "COACHING FOCUS");
        Spinner focus = spinner(activity, FOCUS_LABELS);
        content.addView(focus, fieldParams(activity));

        addLabel(content, activity, "YOUR QUESTION");
        EditText question = edit(activity, "Example: How can I improve my chess opening development?", 3, 500);
        question.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        content.addView(question, fieldParams(activity));

        addLabel(content, activity, "OPTIONAL GAME CONTEXT");
        EditText context = edit(activity, "Optional: board position, FEN, last move or Snooker table layout. Do not enter passwords or business information.", 3, 1400);
        context.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        content.addView(context, fieldParams(activity));

        TextView status = text(activity,
                "Up to 10 coaching questions per hour for each player. An internet connection and an enabled AI provider are required.",
                10, MUTED, false);
        status.setPadding(0, dp(activity, 10), 0, dp(activity, 10));
        content.addView(status);

        TextView answer = text(activity, "", 13, NAVY, false);
        answer.setTextIsSelectable(true);
        answer.setPadding(dp(activity, 13), dp(activity, 12), dp(activity, 13), dp(activity, 12));
        answer.setBackground(panelBackground());
        answer.setVisibility(View.GONE);
        content.addView(answer, fieldParams(activity));

        Button ask = new Button(activity);
        ask.setText("ASK GAME COACH");
        ask.setTextColor(Color.WHITE);
        ask.setTextSize(12);
        ask.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        ask.setAllCaps(false);
        ask.setBackground(buttonBackground());
        ask.setMinHeight(dp(activity, 48));
        LinearLayout.LayoutParams askParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 48));
        askParams.topMargin = dp(activity, 10);
        content.addView(ask, askParams);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("PRIME TRADE · AI GAME COACH")
                .setView(scroll)
                .setNegativeButton("CLOSE", (d, which) -> d.dismiss())
                .create();

        ask.setOnClickListener(v -> {
            String prompt = question.getText().toString().trim();
            if (prompt.length() < 8) {
                status.setText("Please enter a question with at least 8 characters.");
                question.requestFocus();
                return;
            }
            JSONObject payload = new JSONObject();
            String gameCode = GAME_CODES[Math.max(0, Math.min(GAME_CODES.length - 1, game.getSelectedItemPosition()))];
            String focusCode = FOCUS_CODES[Math.max(0, Math.min(FOCUS_CODES.length - 1, focus.getSelectedItemPosition()))];
            try {
                payload.put("game_code", gameCode);
                payload.put("focus", focusCode);
                payload.put("question", prompt);
                payload.put("context", context.getText().toString().trim());
            } catch (Exception error) {
                status.setText("Could not prepare the coaching request. Try again.");
                return;
            }
            ask.setEnabled(false);
            ask.setText("THINKING…");
            status.setText("Connecting to the shared PRIME TRADE Game Coach…");
            answer.setVisibility(View.GONE);
            answer.setText("");
            remote.request("/api/game-zone-coach", "POST", payload, (data, error) ->
                    activity.runOnUiThread(() -> {
                        if (activity.isFinishing() || !dialog.isShowing()) return;
                        ask.setEnabled(true);
                        ask.setText("ASK GAME COACH");
                        if (error != null && !error.trim().isEmpty()) {
                            status.setText(error);
                            return;
                        }
                        if (data == null) {
                            status.setText("Game Coach returned no response. Check the connection and try again.");
                            return;
                        }
                        String advice = data.optString("advice", "").trim();
                        if (!data.optBoolean("ok", false) || advice.isEmpty()) {
                            status.setText(data.optString("error",
                                    "Game Coach is temporarily unavailable. Your game progress is unchanged."));
                            return;
                        }
                        answer.setText(advice);
                        answer.setVisibility(View.VISIBLE);
                        status.setText("Advice received · Verify every move or shot in the game before acting.");
                    }));
        });

        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            int screenHeight = activity.getResources().getDisplayMetrics().heightPixels;
            int maxHeight = Math.max(dp(activity, 360), Math.min(dp(activity, 680), (int) (screenHeight * .76f)));
            scroll.getLayoutParams().height = maxHeight;
            window.setLayout(Math.min(activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 28),
                    dp(activity, 540)), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static void addLabel(LinearLayout root, Activity activity, String value) {
        TextView label = text(activity, value, 9, TEAL, true);
        label.setLetterSpacing(.09f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(activity, 6);
        params.bottomMargin = dp(activity, 4);
        root.addView(label, params);
    }

    private static Spinner spinner(Activity activity, String[] entries) {
        Spinner spinner = new Spinner(activity);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item, entries);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setBackground(panelBackground());
        spinner.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
        return spinner;
    }

    private static EditText edit(Activity activity, String hint, int lines, int maxLength) {
        EditText field = new EditText(activity);
        field.setHint(hint);
        field.setTextColor(NAVY);
        field.setHintTextColor(0xFF8A9BA5);
        field.setTextSize(12);
        field.setGravity(Gravity.TOP | Gravity.START);
        field.setSingleLine(false);
        field.setMinLines(lines);
        field.setMaxLines(lines + 3);
        field.setPadding(dp(activity, 11), dp(activity, 9), dp(activity, 11), dp(activity, 9));
        field.setBackground(panelBackground());
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        return field;
    }

    private static LinearLayout.LayoutParams fieldParams(Activity activity) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(activity, 8);
        return params;
    }

    private static TextView text(Activity activity, String value, int size, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private static GradientDrawable panelBackground() {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xFFF5F8FA);
        shape.setCornerRadius(14);
        shape.setStroke(1, 0xFFD4E0E6);
        return shape;
    }

    private static GradientDrawable buttonBackground() {
        return new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF168C82, 0xFF245B8E});
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
