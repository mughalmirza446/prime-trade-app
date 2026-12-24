package com.primetrade.official;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Native, offline-aware daily business target radar shared by Official Web and Android. */
final class PrimeDailyTargetsView extends LinearLayout {
    interface Actions {
        void refresh();
        void save(JSONObject targets);
    }

    private final boolean canManage;
    private final Actions actions;
    private final GoalRingView salesRing;
    private final GoalRingView collectionsRing;
    private final GoalRingView ordersRing;
    private final TextView salesValue;
    private final TextView collectionsValue;
    private final TextView ordersValue;
    private final TextView salesRemain;
    private final TextView collectionsRemain;
    private final TextView ordersRemain;
    private final TextView status;
    private final TrendView trend;
    private final TextView saveButton;
    private JSONObject snapshot = new JSONObject();

    PrimeDailyTargetsView(Context context, boolean canManage, JSONObject initial, Actions actions) {
        super(context);
        this.canManage = canManage;
        this.actions = actions;
        setOrientation(VERTICAL);
        setPadding(dp(14), dp(14), dp(14), dp(13));
        setBackground(PrimeGameUi.arcadeSurfaceDrawable(context,
                0xFF09263B, 0xFF164B55, 0x9977CFC1, 20, 0xFF73D8C7));
        setElevation(dp(5));
        PrimeGameUi.attachArcadeMotion(this);

        TextView kicker = PrimeGameUi.text(context,
                "PRIME TRADE  ·  DAILY OPERATIONS RADAR", 8, 0xFF8FE0D7, true);
        kicker.setLetterSpacing(.12f);
        addView(kicker, new LayoutParams(-1, -2));

        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setOrientation(HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = PrimeGameUi.text(context, "DAILY GOAL COMMAND", 16, 0xFFFFFFFF, true);
        title.setLetterSpacing(-.025f);
        titleRow.addView(title, new LayoutParams(0, -2, 1f));
        status = PrimeGameUi.text(context, "CHECKING · PKT", 7.5f, 0xFFBCE9DD, true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(8), dp(6), dp(8), dp(6));
        status.setBackground(PrimeGameUi.solid(context, 0x2239C6A1, 0x667ADBC6, 20));
        titleRow.addView(status, new LayoutParams(-2, -2));
        LayoutParams titleLp = new LayoutParams(-1, -2);
        titleLp.topMargin = dp(5);
        addView(titleRow, titleLp);

        TextView subtitle = PrimeGameUi.text(context,
                "Real invoices, customer receipts and orders · Pakistan business date",
                8.5f, 0xFFBBD4D9, false);
        LayoutParams subLp = new LayoutParams(-1, -2);
        subLp.topMargin = dp(4);
        addView(subtitle, subLp);

        LinearLayout cards = new LinearLayout(context);
        cards.setOrientation(HORIZONTAL);
        cards.setGravity(Gravity.CENTER);
        cards.setPadding(0, dp(12), 0, dp(3));

        salesRing = new GoalRingView(context);
        collectionsRing = new GoalRingView(context);
        ordersRing = new GoalRingView(context);
        salesValue = PrimeGameUi.text(context, "PKR 0", 9.5f, ColorWhite.VALUE, true);
        collectionsValue = PrimeGameUi.text(context, "PKR 0", 9.5f, ColorWhite.VALUE, true);
        ordersValue = PrimeGameUi.text(context, "0", 9.5f, ColorWhite.VALUE, true);
        salesRemain = PrimeGameUi.text(context, "Target not set", 7, 0xFFB5D4D3, false);
        collectionsRemain = PrimeGameUi.text(context, "Target not set", 7, 0xFFB5D4D3, false);
        ordersRemain = PrimeGameUi.text(context, "Target not set", 7, 0xFFB5D4D3, false);

        addMetricCell(cards, "SALES", salesRing, salesValue, salesRemain, 0xFF74D6C7);
        addMetricCell(cards, "COLLECTIONS", collectionsRing, collectionsValue, collectionsRemain, 0xFFDDBA7C);
        addMetricCell(cards, "ORDERS", ordersRing, ordersValue, ordersRemain, 0xFF91C9EF);
        addView(cards, new LayoutParams(-1, -2));

        TextView trendLabel = PrimeGameUi.text(context,
                "7-DAY OPERATIONS PULSE", 8, 0xFFE0D1AA, true);
        trendLabel.setLetterSpacing(.1f);
        LayoutParams trendLabelLp = new LayoutParams(-1, -2);
        trendLabelLp.topMargin = dp(10);
        addView(trendLabel, trendLabelLp);

        trend = new TrendView(context);
        LayoutParams trendLp = new LayoutParams(-1, dp(92));
        trendLp.topMargin = dp(4);
        addView(trend, trendLp);

        LinearLayout legend = new LinearLayout(context);
        legend.setOrientation(HORIZONTAL);
        legend.setGravity(Gravity.CENTER_VERTICAL);
        TextView legendSales = PrimeGameUi.text(context, "● Sales", 7, 0xFF92DCCF, true);
        TextView legendCollections = PrimeGameUi.text(context, "● Collections", 7, 0xFFE1C28D, true);
        LinearLayout.LayoutParams legendSalesLp = new LinearLayout.LayoutParams(0, -2, 1f);
        legend.addView(legendSales, legendSalesLp);
        legend.addView(legendCollections, new LayoutParams(0, -2, 1f));
        LayoutParams legendLp = new LayoutParams(-1, -2);
        legendLp.topMargin = dp(1);
        addView(legend, legendLp);

        LinearLayout actionsRow = new LinearLayout(context);
        actionsRow.setOrientation(HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView refreshButton = PrimeGameUi.button(context, "↻  REFRESH", 0xFF17495A,
                0xFFE6F7F1, () -> { if (this.actions != null) this.actions.refresh(); });
        LayoutParams refreshLp = new LayoutParams(0, dp(38), 1f);
        refreshLp.rightMargin = dp(6);
        actionsRow.addView(refreshButton, refreshLp);

        saveButton = PrimeGameUi.button(context, "SET DAILY GOALS", 0xFFD6B171,
                0xFF19384A, this::showEditor);
        LayoutParams saveLp = new LayoutParams(0, dp(38), 1f);
        saveLp.leftMargin = dp(6);
        actionsRow.addView(saveButton, saveLp);
        saveButton.setVisibility(canManage ? VISIBLE : GONE);
        LayoutParams actionsLp = new LayoutParams(-1, -2);
        actionsLp.topMargin = dp(10);
        addView(actionsRow, actionsLp);

        TextView foot = PrimeGameUi.text(context,
                "Targets are Owner-controlled. This panel never changes a bill, receipt or stock record.",
                7, 0xFFA7C8C9, false);
        foot.setLineSpacing(dp(2), 1f);
        LayoutParams footLp = new LayoutParams(-1, -2);
        footLp.topMargin = dp(8);
        addView(foot, footLp);

        setData(initial == null ? new JSONObject() : initial);
    }

    private void addMetricCell(LinearLayout host, String label, GoalRingView ring,
                               TextView value, TextView remaining, int accent) {
        LinearLayout cell = new LinearLayout(getContext());
        cell.setOrientation(VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(4), dp(9), dp(4), dp(9));
        cell.setBackground(PrimeGameUi.arcadeSurfaceDrawable(getContext(),
                0xFF14394D, 0xFF0D2C3E, 0x557AC9C3, 15, accent));
        cell.setElevation(dp(2));
        PrimeGameUi.attachArcadeMotion(cell);

        TextView heading = PrimeGameUi.text(getContext(), label, 7, 0xFFB5DCD8, true);
        heading.setGravity(Gravity.CENTER);
        heading.setLetterSpacing(.08f);
        cell.addView(heading, new LayoutParams(-1, -2));

        LayoutParams ringLp = new LayoutParams(dp(62), dp(62));
        ringLp.topMargin = dp(6);
        cell.addView(ring, ringLp);

        value.setGravity(Gravity.CENTER);
        value.setMaxLines(1);
        value.setTextSize(8.5f);
        LayoutParams valueLp = new LayoutParams(-1, -2);
        valueLp.topMargin = dp(5);
        cell.addView(value, valueLp);

        remaining.setGravity(Gravity.CENTER);
        remaining.setMaxLines(2);
        LayoutParams remainLp = new LayoutParams(-1, -2);
        remainLp.topMargin = dp(3);
        cell.addView(remaining, remainLp);

        LayoutParams cellLp = new LayoutParams(0, -2, 1f);
        cellLp.leftMargin = dp(3);
        cellLp.rightMargin = dp(3);
        host.addView(cell, cellLp);
    }

    void setConnectionState(String value, boolean isWarning) {
        if (status == null) return;
        status.setText(value == null ? "SYNC STATUS" : value.toUpperCase(java.util.Locale.ROOT));
        status.setTextColor(isWarning ? 0xFFFFD99D : 0xFFBCE9DD);
        status.setBackground(PrimeGameUi.solid(getContext(),
                isWarning ? 0x335C4224 : 0x2239C6A1,
                isWarning ? 0x88D0A45E : 0x667ADBC6, 20));
    }

    void setData(JSONObject value) {
        snapshot = value == null ? new JSONObject() : value;
        JSONObject targets = snapshot.optJSONObject("targets");
        JSONObject actual = snapshot.optJSONObject("actual");
        if (targets == null) targets = new JSONObject();
        if (actual == null) actual = new JSONObject();

        double salesTarget = finite(targets.optDouble("sales"));
        double collectionsTarget = finite(targets.optDouble("collections"));
        double ordersTarget = finite(targets.optDouble("orders"));
        double salesActual = finite(actual.optDouble("sales"));
        double collectionsActual = finite(actual.optDouble("collections"));
        double ordersActual = finite(actual.optDouble("orders"));

        updateGoal(salesRing, salesValue, salesRemain, salesActual, salesTarget, true);
        updateGoal(collectionsRing, collectionsValue, collectionsRemain,
                collectionsActual, collectionsTarget, true);
        updateGoal(ordersRing, ordersValue, ordersRemain, ordersActual, ordersTarget, false);

        JSONArray rows = snapshot.optJSONArray("trend");
        trend.setData(rows == null ? new JSONArray() : rows);
        if (canManage && saveButton != null) saveButton.setVisibility(VISIBLE);
    }

    private void updateGoal(GoalRingView ring, TextView value, TextView remaining,
                            double actual, double target, boolean currency) {
        int percentage = PrimeDailyGoalMath.percentage(actual, target);
        ring.setProgress(percentage);
        value.setText(currency ? money(actual) + (target > 0 ? " / " + money(target) : " actual") :
                number(actual) + (target > 0 ? " / " + number(target) : " actual"));
        if (target <= 0) {
            remaining.setText("Target not set");
            remaining.setTextColor(0xFFB5D4D3);
        } else if (PrimeDailyGoalMath.achieved(actual, target)) {
            remaining.setText("GOAL ACHIEVED");
            remaining.setTextColor(0xFFFFD58F);
        } else {
            double left = PrimeDailyGoalMath.remaining(actual, target);
            remaining.setText(currency ? money(left) + " left" : number(left) + " left");
            remaining.setTextColor(0xFFB5D4D3);
        }
    }

    private void showEditor() {
        if (!canManage || actions == null) return;
        JSONObject targets = snapshot.optJSONObject("targets");
        if (targets == null) targets = new JSONObject();

        LinearLayout fields = new LinearLayout(getContext());
        fields.setOrientation(VERTICAL);
        fields.setPadding(dp(4), dp(4), dp(4), dp(3));
        EditText sales = editorField(fields, "Daily sales target · PKR",
                decimal(targets.optDouble("sales")));
        EditText collections = editorField(fields, "Daily collections target · PKR",
                decimal(targets.optDouble("collections")));
        EditText orders = editorField(fields, "Daily orders target · whole number",
                decimal(targets.optDouble("orders")));
        orders.setInputType(InputType.TYPE_CLASS_NUMBER);

        AlertDialog dialog = new AlertDialog.Builder(getContext())
                .setTitle("Set PRIME TRADE daily goals")
                .setMessage("Enter Owner-approved targets for the Pakistan business day. Use 0 to disable a goal.")
                .setView(fields)
                .setNegativeButton("Cancel", (d, which) -> d.dismiss())
                .setPositiveButton("Save goals", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    try {
                        double salesValue = parseTarget(sales.getText().toString());
                        double collectionValue = parseTarget(collections.getText().toString());
                        double orderValue = parseTarget(orders.getText().toString());
                        if (orderValue != Math.rint(orderValue)) {
                            throw new IllegalArgumentException("Orders target must be a whole number.");
                        }
                        JSONObject body = new JSONObject();
                        body.put("sales_target", salesValue);
                        body.put("collections_target", collectionValue);
                        body.put("orders_target", (long)orderValue);
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                        actions.save(body);
                        dialog.dismiss();
                    } catch (Exception error) {
                        android.widget.Toast.makeText(getContext(),
                                error.getMessage() == null ? "Check the target values." : error.getMessage(),
                                android.widget.Toast.LENGTH_LONG).show();
                    }
                }));
        dialog.show();
    }

    private EditText editorField(LinearLayout parent, String label, String value) {
        TextView title = PrimeGameUi.text(getContext(), label, 9, 0xFF526876, true);
        LayoutParams titleLp = new LayoutParams(-1, -2);
        titleLp.topMargin = dp(7);
        parent.addView(title, titleLp);

        EditText input = new EditText(getContext());
        input.setSingleLine(true);
        input.setText(value);
        input.setTextSize(14);
        input.setTextColor(0xFF143346);
        input.setPadding(dp(11), 0, dp(11), 0);
        input.setBackground(PrimeGameUi.solid(getContext(), 0xFFF6FAF9, 0xFFD3E2DE, 11));
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LayoutParams inputLp = new LayoutParams(-1, dp(43));
        inputLp.topMargin = dp(4);
        parent.addView(input, inputLp);
        return input;
    }

    private double parseTarget(String text) {
        String raw = text == null ? "" : text.trim();
        if (raw.isEmpty()) throw new IllegalArgumentException("All three daily targets are required. Use 0 when not used.");
        try {
            double value = Double.parseDouble(raw);
            if (!Double.isFinite(value) || value < 0 || value > 1_000_000_000_000d) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Enter a valid target of zero or greater.");
        }
    }

    private static double finite(double value) { return Double.isFinite(value) && value > 0 ? value : 0d; }
    private String money(double value) {
        return "PKR " + Math.round(value * 100d) / 100d;
    }
    private String number(double value) {
        return String.format(java.util.Locale.US, "%.0f", value);
    }
    private String decimal(double value) {
        if (!Double.isFinite(value) || value < 0) return "0";
        return value == Math.rint(value) ? String.format(java.util.Locale.US, "%.0f", value)
                : String.format(java.util.Locale.US, "%.2f", value);
    }
    private int dp(float value) { return PrimeGameUi.dp(getContext(), value); }

    private static final class ColorWhite {
        static final int VALUE = 0xFFFFFFFF;
    }

    private static final class GoalRingView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int progress;

        GoalRingView(Context context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }
        void setProgress(int value) {
            progress = Math.max(0, Math.min(100, value));
            invalidate();
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float density = getResources().getDisplayMetrics().density;
            float side = Math.min(getWidth(), getHeight());
            float center = side / 2f, radius = side / 2f - 5f * density;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(5f * density);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0x334ED1BD);
            canvas.drawCircle(center, center, radius, paint);
            paint.setColor(progress >= 100 ? 0xFFFFD18A : 0xFF76D7C7);
            RectF arc = new RectF(center - radius, center - radius, center + radius, center + radius);
            canvas.drawArc(arc, -90f, 360f * progress / 100f, false, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
            paint.setTextSize(15f * density);
            canvas.drawText(progress + "%", center, center + 5f * density, paint);
        }
    }

    private static final class TrendView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final double[] sales = new double[7];
        private final double[] collections = new double[7];
        private final String[] labels = new String[7];

        TrendView(Context context) {
            super(context);
            setContentDescription("Seven-day sales and collections bar chart from verified Official records.");
        }

        void setData(JSONArray rows) {
            for (int i = 0; i < 7; i++) {
                JSONObject row = rows.optJSONObject(i);
                sales[i] = row == null ? 0 : Math.max(0, row.optDouble("sales"));
                collections[i] = row == null ? 0 : Math.max(0, row.optDouble("collections"));
                String date = row == null ? "" : row.optString("date", "");
                labels[i] = date.length() >= 10 ? date.substring(8, 10) : "—";
            }
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float density = getResources().getDisplayMetrics().density;
            float width = getWidth(), height = getHeight();
            float left = 5f * density, right = width - left;
            float top = 6f * density, baseline = height - 17f * density;
            float chartHeight = Math.max(10f * density, baseline - top);
            double max = 1d;
            for (int i = 0; i < 7; i++) max = Math.max(max, Math.max(sales[i], collections[i]));

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(.6f * density);
            paint.setColor(0x3374B6B8);
            for (int grid = 0; grid < 3; grid++) {
                float y = top + chartHeight * grid / 2f;
                canvas.drawLine(left, y, right, y, paint);
            }

            float slot = (right - left) / 7f;
            for (int i = 0; i < 7; i++) {
                float center = left + slot * (i + .5f);
                float barWidth = Math.min(9f * density, slot * .25f);
                float saleHeight = (float)(sales[i] / max) * chartHeight;
                float collectHeight = (float)(collections[i] / max) * chartHeight;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF6BCBBA);
                canvas.drawRoundRect(center - barWidth - density, baseline - saleHeight,
                        center - density, baseline, 3f * density, 3f * density, paint);
                paint.setColor(0xFFD9B477);
                canvas.drawRoundRect(center + density, baseline - collectHeight,
                        center + barWidth + density, baseline, 3f * density, 3f * density, paint);
                paint.setColor(0xFF9FC5C5);
                paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
                paint.setTextSize(8f * density);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(labels[i], center, height - 3f * density, paint);
            }
        }
    }
}
