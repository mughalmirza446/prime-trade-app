package com.primetrade.official;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Native tournament browser for PRIME TRADE Game Zone.
 * All membership, bracket and result changes are validated by the shared server API.
 */
final class PrimeNativeTournamentHub {
    private static final String API = "/api/game-zone-hub";

    private PrimeNativeTournamentHub() { }

    static void open(Context context, NativeWorkspaceView.RemoteAction remote) {
        if (remote == null) {
            Toast.makeText(context, "PRIME TRADE tournament service is unavailable.", Toast.LENGTH_LONG).show();
            return;
        }
        new Screen(context, remote).show();
    }

    private static final class Screen {
        private final Context context;
        private final NativeWorkspaceView.RemoteAction remote;
        private AlertDialog dialog;
        private LinearLayout root;
        private LinearLayout cards;
        private TextView status;
        private JSONObject dashboard;
        private String userId = "";
        private boolean owner;

        Screen(Context context, NativeWorkspaceView.RemoteAction remote) {
            this.context = context;
            this.remote = remote;
        }

        void show() {
            ScrollView scroll = new ScrollView(context);
            scroll.setFillViewport(true);
            root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(14), dp(12), dp(14), dp(16));
            root.setBackgroundColor(0xFFF1F5F8);
            scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
            dialog = new AlertDialog.Builder(context)
                    .setTitle("PRIME TRADE · TOURNAMENT HUB")
                    .setView(scroll)
                    .setNegativeButton("CLOSE", (d, w) -> d.dismiss())
                    .create();
            dialog.show();
            refresh();
        }

        private boolean visible() {
            return dialog != null && dialog.isShowing();
        }

        private void refresh() {
            remote.request(API, "GET", null, (data, error) -> {
                if (!visible()) return;
                if (error != null || data == null) {
                    showError("Tournament list could not load · " + shortText(error));
                    return;
                }
                dashboard = data;
                JSONObject player = data.optJSONObject("player");
                userId = player == null ? "" : player.optString("user_id", "");
                owner = data.optBoolean("owner", false) || data.optBoolean("is_owner", false)
                        || (player != null && (player.optBoolean("is_owner", false)
                        || "owner".equalsIgnoreCase(player.optString("role", ""))));
                render();
            });
        }

        private void render() {
            root.removeAllViews();
            TextView intro = text("ONLINE SINGLE-ELIMINATION CUPS", 10, 0xFF1E5971, true);
            root.addView(intro);
            TextView note = text("Create or join a tournament, follow each bracket round, and let BYE players advance automatically. Only the organiser or PRIME TRADE Owner can confirm a pairing result.", 10, 0xFF536B7B, false);
            addTop(note, 6);
            status = text("SYNCED · SERVER-VALIDATED TOURNAMENTS", 9, 0xFF176A59, true);
            addTop(status, 10);
            root.addView(status, new LinearLayout.LayoutParams(-1, -2));

            Button create = actionButton("＋  CREATE TOURNAMENT", true);
            addTop(create, 10);
            create.setOnClickListener(v -> createTournamentDialog());

            cards = new LinearLayout(context);
            cards.setOrientation(LinearLayout.VERTICAL);
            addTop(cards, 10);
            root.addView(text("TOURNAMENT LIST", 10, 0xFF1E5971, true));
            root.addView(cards, new LinearLayout.LayoutParams(-1, -2));
            JSONArray tournaments = dashboard == null ? null : dashboard.optJSONArray("tournaments");
            if (tournaments == null || tournaments.length() == 0) {
                TextView empty = text("No tournament has been created yet. Create a cup and invite approved PRIME TRADE Game Zone players.", 11, 0xFF536B7B, false);
                addCard(empty);
            } else {
                for (int i = 0; i < tournaments.length(); i++) {
                    JSONObject tournament = tournaments.optJSONObject(i);
                    if (tournament != null) renderTournament(tournament);
                }
            }

            TextView footer = text("RESULT INTEGRITY · Pairing winners are organiser-confirmed. The server checks tournament membership and bracket order; it does not claim an unlinked match score is independently verified.", 9, 0xFF697E8D, false);
            addTop(footer, 12);
        }

        private void renderTournament(JSONObject t) {
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(11), dp(12), dp(12));
            card.setBackground(panel(0xFFFFFFFF, 13, 0xFFD4E1E9));
            addCard(card);

            String title = t.optString("title", "PRIME TRADE Tournament");
            String game = t.optString("game_name", t.optString("game_code", "Game"));
            String code = t.optString("code", "------");
            String state = t.optString("status", "open").toUpperCase(java.util.Locale.ROOT);
            addCardLine(card, title, 15, 0xFF173B53, true);
            addCardLine(card, game + "  ·  " + state, 9, 0xFF267D78, true);
            addCardLine(card, "CODE " + code + "  ·  " + t.optInt("participant_count", 0)
                    + " / " + t.optInt("max_players", 8) + " PLAYERS", 9, 0xFF647988, true);

            JSONArray participants = t.optJSONArray("participants");
            boolean joined = containsUser(participants, userId);
            boolean manager = owner || userId.equals(t.optString("organizer_user_id", ""));
            String id = t.optString("id", "");

            LinearLayout actions = new LinearLayout(context);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            addTop(card, 9);
            card.addView(actions, new LinearLayout.LayoutParams(-1, -2));

            if ("open".equals(t.optString("status", "")) && !joined
                    && t.optInt("participant_count", 0) < t.optInt("max_players", 8)) {
                Button join = actionButton("JOIN", true);
                actions.addView(join, new LinearLayout.LayoutParams(0, dp(40), 1f));
                join.setOnClickListener(v -> joinTournament(code));
            }
            if ("open".equals(t.optString("status", "")) && manager && t.optInt("participant_count", 0) >= 2) {
                Button start = actionButton("START BRACKET", false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
                if (actions.getChildCount() > 0) lp.leftMargin = dp(7);
                actions.addView(start, lp);
                start.setOnClickListener(v -> startTournament(id));
            }
            if ("open".equals(t.optString("status", "")) && joined) {
                addCardLine(card, "You are registered. The organiser will start the bracket when enough players have joined.", 9, 0xFF607B8A, false);
            }

            JSONArray bracket = t.optJSONArray("bracket");
            if ("live".equals(t.optString("status", "")) && bracket != null) {
                for (int r = 0; r < bracket.length(); r++) {
                    JSONObject round = bracket.optJSONObject(r);
                    if (round == null) continue;
                    addCardLine(card, round.optString("title", "ROUND " + round.optInt("round", r + 1)), 10, 0xFF1D5870, true);
                    JSONArray pairs = round.optJSONArray("pairs");
                    if (pairs == null) continue;
                    for (int k = 0; k < pairs.length(); k++) {
                        JSONObject pair = pairs.optJSONObject(k);
                        if (pair == null) continue;
                        renderPair(card, t, round, pair, r == bracket.length() - 1, manager);
                    }
                }
            }
            if ("completed".equals(t.optString("status", ""))) {
                addCardLine(card, "🏆 CHAMPION  ·  " + t.optString("winner_name", "Winner"), 11, 0xFF8B6127, true);
            }
        }

        private void renderPair(LinearLayout card, JSONObject tournament, JSONObject round,
                                JSONObject pair, boolean currentRound, boolean manager) {
            JSONObject a = pair.optJSONObject("player_a"), b = pair.optJSONObject("player_b");
            String nameA = a == null ? "TBD" : a.optString("display_name", "Player 1");
            String nameB = b == null ? "BYE" : b.optString("display_name", "Player 2");
            String winnerId = pair.optString("winner_user_id", "");
            String statusValue = pair.optString("status", "pending");
            String label = nameA + "   VS   " + nameB;
            if (!winnerId.isEmpty()) {
                boolean wonA = a != null && winnerId.equals(a.optString("user_id", ""));
                label += "   ·   WINNER: " + (wonA ? nameA : nameB);
            } else if ("bye".equals(statusValue)) {
                label += "   ·   BYE";
            } else {
                label += "   ·   AWAITING RESULT";
            }
            LinearLayout match = new LinearLayout(context);
            match.setOrientation(LinearLayout.VERTICAL);
            match.setPadding(dp(9), dp(8), dp(9), dp(8));
            match.setBackground(panel(0xFFF4F7FA, 9, 0xFFDCE6EC));
            addTop(match, 5);
            card.addView(match, new LinearLayout.LayoutParams(-1, -2));
            addCardLine(match, label, 9, winnerId.isEmpty() ? 0xFF4F6678 : 0xFF8B6127, true);
            if (manager && currentRound && "pending".equals(statusValue) && a != null && b != null) {
                Button confirm = actionButton("CONFIRM PAIR RESULT", false);
                addTop(match, 5);
                match.addView(confirm, new LinearLayout.LayoutParams(-1, dp(36)));
                confirm.setOnClickListener(v -> chooseWinner(tournament, round, pair, a, b));
            }
        }

        private void chooseWinner(JSONObject tournament, JSONObject round, JSONObject pair,
                                  JSONObject a, JSONObject b) {
            String[] choices = {
                    a.optString("display_name", "Player 1"),
                    b.optString("display_name", "Player 2")
            };
            new AlertDialog.Builder(context)
                    .setTitle("Select the confirmed pairing winner")
                    .setItems(choices, (d, which) -> {
                        JSONObject body = new JSONObject();
                        try {
                            body.put("action", "tournament_pair_result");
                            body.put("id", tournament.optString("id", ""));
                            body.put("round", round.optInt("round", 1));
                            body.put("pair_id", pair.optString("pair_id", ""));
                            body.put("winner_user_id", (which == 0 ? a : b).optString("user_id", ""));
                        } catch (JSONException ignored) { }
                        sendAction(body, "Pair result saved. The next round will appear when every pairing is confirmed.");
                    })
                    .setNegativeButton("CANCEL", null)
                    .show();
        }

        private void createTournamentDialog() {
            LinearLayout form = new LinearLayout(context);
            form.setOrientation(LinearLayout.VERTICAL);
            form.setPadding(dp(16), dp(10), dp(16), dp(4));

            TextView titleLabel = text("TOURNAMENT NAME", 9, 0xFF536B7B, true);
            form.addView(titleLabel);
            EditText title = new EditText(context);
            title.setSingleLine(true);
            title.setHint("PRIME TRADE Championship");
            form.addView(title, new LinearLayout.LayoutParams(-1, dp(52)));

            form.addView(text("GAME", 9, 0xFF536B7B, true));
            Spinner game = new Spinner(context);
            game.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item,
                    new String[]{"Chess Pro", "Checkers Pro", "Connect Four", "Tic-Tac-Toe Arena"}));
            form.addView(game);

            form.addView(text("MAXIMUM PLAYERS", 9, 0xFF536B7B, true));
            Spinner capacity = new Spinner(context);
            capacity.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item,
                    new String[]{"4", "8", "16", "32"}));
            capacity.setSelection(1);
            form.addView(capacity);

            new AlertDialog.Builder(context)
                    .setTitle("CREATE ONLINE TOURNAMENT")
                    .setView(form)
                    .setNegativeButton("CANCEL", null)
                    .setPositiveButton("CREATE", (d, which) -> {
                        String name = title.getText().toString().trim();
                        if (name.length() < 3) {
                            Toast.makeText(context, "Tournament name must contain at least 3 characters.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        String[] games = {"chess", "checkers", "connect", "tictactoe"};
                        JSONObject body = new JSONObject();
                        try {
                            body.put("action", "tournament_create");
                            body.put("title", name);
                            body.put("game_code", games[game.getSelectedItemPosition()]);
                            body.put("max_players", Integer.parseInt(String.valueOf(capacity.getSelectedItem())));
                        } catch (Exception ignored) { }
                        sendAction(body, "Tournament created. Share its six-character code with approved Game Zone players.");
                    })
                    .show();
        }

        private void joinTournament(String code) {
            JSONObject body = new JSONObject();
            try { body.put("action", "tournament_join"); body.put("code", code); }
            catch (JSONException ignored) { }
            sendAction(body, "You joined the tournament.");
        }

        private void startTournament(String id) {
            JSONObject body = new JSONObject();
            try { body.put("action", "tournament_start"); body.put("id", id); }
            catch (JSONException ignored) { }
            sendAction(body, "Bracket started. Pairings are ready.");
        }

        private void sendAction(JSONObject body, String successMessage) {
            if (!visible()) return;
            status.setText("SENDING · SERVER IS VALIDATING THIS TOURNAMENT ACTION…");
            remote.request(API, "POST", body, (data, error) -> {
                if (!visible()) return;
                if (error != null || data == null) {
                    showError("Tournament action failed · " + shortText(error));
                    return;
                }
                status.setText(successMessage);
                refresh();
            });
        }

        private void showError(String message) {
            if (status != null) status.setText(message);
            Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        }

        private boolean containsUser(JSONArray participants, String id) {
            if (participants == null || id == null || id.isEmpty()) return false;
            for (int i = 0; i < participants.length(); i++) {
                JSONObject participant = participants.optJSONObject(i);
                if (participant != null && id.equals(participant.optString("user_id", ""))) return true;
            }
            return false;
        }

        private void addCard(View view) {
            addTop(view, 8);
            cards.addView(view, new LinearLayout.LayoutParams(-1, -2));
        }

        private void addCardLine(LinearLayout card, String value, float size, int color, boolean bold) {
            TextView view = text(value, size, color, bold);
            addTop(view, 4);
            card.addView(view, new LinearLayout.LayoutParams(-1, -2));
        }

        private void addTop(View view, int dp) {
            if (view.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                ((LinearLayout.LayoutParams) view.getLayoutParams()).topMargin = dp(dp);
            } else {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = dp(dp);
                view.setLayoutParams(lp);
            }
        }

        private TextView text(String value, float size, int color, boolean bold) {
            TextView view = new TextView(context);
            view.setText(value);
            view.setTextColor(color);
            view.setTextSize(size);
            if (bold) view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            return view;
        }

        private Button actionButton(String label, boolean primary) {
            Button button = new Button(context);
            button.setText(label);
            button.setTextSize(9);
            button.setAllCaps(false);
            button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            button.setTextColor(primary ? 0xFF12364C : 0xFF31566B);
            button.setBackground(panel(primary ? 0xFFFFD783 : 0xFFE7F0F5, 10,
                    primary ? 0xFFFFECC3 : 0xFFD1E0E9));
            return button;
        }

        private GradientDrawable panel(int color, int radius, int stroke) {
            GradientDrawable drawable = new GradientDrawable();
            drawable.setColor(color);
            drawable.setCornerRadius(dp(radius));
            if (stroke != 0) drawable.setStroke(dp(1), stroke);
            return drawable;
        }

        private int dp(float value) {
            return Math.round(value * context.getResources().getDisplayMetrics().density);
        }

        private String shortText(String value) {
            String clean = String.valueOf(value == null ? "" : value).replace('\n', ' ').trim();
            return clean.length() > 110 ? clean.substring(0, 110) + "…" : clean;
        }
    }
}
