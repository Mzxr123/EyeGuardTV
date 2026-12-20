package com.family.pguard;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Activity {

    // 关机时间范围：22:00 ~ 24:00，30分钟一档
    private static final int SHUT_MIN = 22 * 60;
    private static final int SHUT_MAX = 24 * 60;
    // 早上允许开机时间范围：05:00 ~ 10:00，30分钟一档
    private static final int MORN_MIN = 5 * 60;
    private static final int MORN_MAX = 10 * 60;
    private static final int STEP = 30;
    // 下午禁用（午休）时间轴范围：13:00(1:00) ~ 18:00(6:00)，30分钟一档
    private static final int AFT_MIN = 13 * 60;
    private static final int AFT_MAX = 18 * 60;

    private LinearLayout body;
    private TextView summaryView;

    private int ws, we, me;
    private boolean mOn, mStrict, lOn, lStrict;
    private int mDur, mEvery, lDur, lEvery;
    private int ovLead;
    private boolean aOn;
    private int aStart, aEnd;
    private boolean showClock;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Config.load(this);
        ws = Config.weekdayStart;
        we = Config.weekendStart;
        me = Config.morningEnd;
        mOn = Config.miniOn;
        mDur = Config.miniDur;
        mEvery = Config.miniEvery;
        mStrict = Config.miniStrict;
        lOn = Config.longOn;
        lDur = Config.longDur;
        lEvery = Config.longEvery;
        lStrict = Config.longStrict;
        ovLead = Config.ovLead;
        aOn = Config.afternoonOn;
        aStart = snapHalfHour(Config.afternoonStart, AFT_MIN, AFT_MAX - STEP);
        aEnd = snapHalfHour(Config.afternoonEnd, AFT_MIN + STEP, AFT_MAX);
        if (aEnd <= aStart) aEnd = Math.min(AFT_MAX, aStart + STEP);
        showClock = Config.showClock;

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF0D1116);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(56), dp(26), dp(56), dp(30));
        sv.addView(body);
        setContentView(sv);

        TextView title = new TextView(this);
        title.setText("护眼TV · 规则设置");
        title.setTextColor(0xFF4CAF50);
        title.setTextSize(28);
        body.addView(title);

        summaryView = new TextView(this);
        summaryView.setTextColor(0xFFB0BEC5);
        summaryView.setTextSize(14);
        summaryView.setPadding(0, dp(8), 0, dp(4));
        body.addView(summaryView);

        TextView tip = new TextView(this);
        tip.setText("方向键选中滑杆后，按 ◀ ▶ 调整（每按一次走一格）；勾选框按 OK 切换。改完点最下面「保存」。");
        tip.setTextColor(0xFF78909C);
        tip.setTextSize(13);
        tip.setPadding(0, 0, 0, dp(8));
        body.addView(tip);

        // ================= 小憩 =================
        LinearLayout c1 = newCard();
        cardTitle(c1, "小憩", "频率高、时间短的休息，用来伸个懒腰、看看远处。");
        checkRow(c1, "启用「小憩」", mOn, v -> { mOn = v; refreshSummary(); });
        sliderRow(c1, "持续时间", 1, 1, 20, mDur, v -> v + " 分", v -> { mDur = v; refreshSummary(); });
        sliderRow(c1, "每", 5, 5, 120, mEvery, v -> v + " 分", v -> { mEvery = v; refreshSummary(); });
        checkRow(c1, "启用「小憩」的严格模式（不能跳过）", mStrict, v -> { mStrict = v; refreshSummary(); });

        // ================= 休息 =================
        LinearLayout c2 = newCard();
        cardTitle(c2, "休息", "频率低、时间长的休息，让眼睛彻底放松一下。");
        checkRow(c2, "启用「休息」", lOn, v -> { lOn = v; refreshSummary(); });
        sliderRow(c2, "持续时间", 1, 1, 30, lDur, v -> v + " 分", v -> { lDur = v; refreshSummary(); });
        sliderRow(c2, "每", 15, 15, 240, lEvery, v -> v + " 分", v -> { lEvery = v; refreshSummary(); });
        checkRow(c2, "启用「休息」的严格模式（不能跳过）", lStrict, v -> { lStrict = v; refreshSummary(); });

        // ================= 悬浮倒计时 =================
        LinearLayout c0 = newCard();
        cardTitle(c0, "悬浮倒计时", "右上角白色大数字显示当前时间（24小时制，桌面和系统应用里不显示）；休息快到时屏幕正上方居中显示红色剩余时间（只显示数字）。");
        checkRow(c0, "显示当前时间（右上角白色数字）", showClock, v -> { showClock = v; refreshSummary(); });
        sliderRow(c0, "出现时机", 0, 5, 120, Math.max(0, ovLead - ovLead % 5),
                v -> (v == 0 ? "一直显示" : "最后 " + v + " 分"),
                v -> { ovLead = v; refreshSummary(); });

        // ================= 下午禁用 =================
        LinearLayout c4 = newCard();
        cardTitle(c4, "下午禁用（午休）", "每天到点自动锁定（显示「快去睡午觉」），到结束时间自动解锁；期间不能观看。时间轴 1:00–6:00，半小时一档。");
        checkRow(c4, "启用「下午禁用」", aOn, v -> { aOn = v; refreshSummary(); });
        sliderRow(c4, "开始时间", AFT_MIN, STEP, AFT_MAX - STEP, aStart, this::clockText, v -> { aStart = v; refreshSummary(); });
        sliderRow(c4, "结束时间", AFT_MIN + STEP, STEP, AFT_MAX, aEnd, this::clockText, v -> { aEnd = v; refreshSummary(); });

        // ================= 自动关机 =================
        LinearLayout c3 = newCard();
        cardTitle(c3, "自动关机", "周五、周六晚按「休息日」执行；周日～周四晚按「工作日」执行。");
        sliderRow(c3, "工作日关机", SHUT_MIN, STEP, SHUT_MAX, ws, this::clockText, v -> { ws = v; refreshSummary(); });
        sliderRow(c3, "休息日关机", SHUT_MIN, STEP, SHUT_MAX, we, this::clockText, v -> { we = v; refreshSummary(); });
        sliderRow(c3, "早上允许开机", MORN_MIN, STEP, MORN_MAX, me, this::clockText, v -> { me = v; refreshSummary(); });

        // ================= 按钮 =================
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(0, dp(22), 0, 0);

        Button save = new Button(this);
        save.setText("保存");
        save.setTextSize(18);
        styleBtn(save);
        save.setOnClickListener(v -> doSave());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        lp1.rightMargin = dp(12);
        bar.addView(save, lp1);

        Button reset = new Button(this);
        reset.setText("恢复默认");
        reset.setTextSize(18);
        styleBtn(reset);
        reset.setOnClickListener(v -> {
            ws = Config.DEF_WEEKDAY;
            we = Config.DEF_WEEKEND;
            me = Config.DEF_MORNING;
            mOn = Config.DEF_MINI_ON;
            mDur = Config.DEF_MINI_DUR;
            mEvery = Config.DEF_MINI_EVERY;
            mStrict = Config.DEF_MINI_STRICT;
            lOn = Config.DEF_LONG_ON;
            lDur = Config.DEF_LONG_DUR;
            lEvery = Config.DEF_LONG_EVERY;
            lStrict = Config.DEF_LONG_STRICT;
            ovLead = Config.DEF_OV_LEAD;
            aOn = Config.DEF_AFTERNOON_ON;
            aStart = Config.DEF_AFTERNOON_START;
            aEnd = Config.DEF_AFTERNOON_END;
            showClock = Config.DEF_SHOW_CLOCK;
            Toast.makeText(this, "已填回默认值，记得点「保存」", Toast.LENGTH_LONG).show();
            recreate();
        });
        bar.addView(reset, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        body.addView(bar);

        Button back = new Button(this);
        back.setText("返回（不保存）");
        back.setTextSize(16);
        styleBtn(back);
        back.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp3.topMargin = dp(10);
        body.addView(back, lp3);

        refreshSummary();
        save.requestFocus();
    }

    private void refreshSummary() {
        String mini = mOn ? ("小憩 " + mEvery + "分/" + mDur + "分" + (mStrict ? "·严格" : "")) : "小憩 关";
        String lg = lOn ? ("休息 " + lEvery + "分/" + lDur + "分" + (lStrict ? "·严格" : "")) : "休息 关";
        summaryView.setText(mini + "　" + lg + "　倒计时"
                + (ovLead == 0 ? "常显" : "最后" + ovLead + "分")
                + "　当前时间" + (showClock ? "开" : "关") + "\n下午禁用 "
                + (aOn ? (clockText(aStart) + "–" + clockText(aEnd)) : "关")
                + "　工作日 " + clockText(ws) + " 关机　休息日 "
                + clockText(we) + " 关机　" + clockText(me) + " 后允许开机");
    }

    private String clockText(int v) {
        if (v >= 24 * 60) return "24:00";
        return String.format(java.util.Locale.CHINA, "%02d:%02d", v / 60, v % 60);
    }

    /** 统一按钮外观：聚焦时整块翻白 + 粗绿边，遥控器上一眼能看到光标 */
    private void styleBtn(Button b) {
        b.setBackgroundResource(R.drawable.btn_solid);
        b.setTextColor(getResources().getColorStateList(R.color.btn_text));
        b.setAllCaps(false);
        b.setPadding(dp(24), dp(14), dp(24), dp(14));
    }

    private LinearLayout newCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.card_bg);
        card.setPadding(dp(22), dp(16), dp(22), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        body.addView(card, lp);
        return card;
    }

    private void cardTitle(LinearLayout parent, String title, String desc) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(0xFFFFD54F);
        t.setTextSize(21);
        parent.addView(t);

        TextView s = new TextView(this);
        s.setText(desc);
        s.setTextColor(0xFF78909C);
        s.setTextSize(12);
        s.setPadding(0, dp(2), 0, dp(8));
        parent.addView(s);
    }

    private void checkRow(LinearLayout parent, String label, boolean init, BoolSetter setter) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setTextSize(17);
        cb.setTextColor(getResources().getColorStateList(R.color.row_text));
        cb.setBackgroundResource(R.drawable.row_bg);
        cb.setChecked(init);
        cb.setPadding(dp(10), dp(10), dp(10), dp(10));
        cb.setOnCheckedChangeListener((buttonView, isChecked) -> setter.set(isChecked));
        parent.addView(cb);
    }

    private void sliderRow(LinearLayout parent, String label, int min, int step, int max,
                           int init, Fmt fmt, IntSetter setter) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(8), dp(14), dp(8));

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(0xFFB0BEC5);
        l.setTextSize(16);
        row.addView(l, new LinearLayout.LayoutParams(dp(130), LinearLayout.LayoutParams.WRAP_CONTENT));

        final TextView val = new TextView(this);
        val.setText(fmt.text(init));
        val.setTextColor(0xFFFFFFFF);
        val.setTextSize(22);
        val.getPaint().setFakeBoldText(true);
        val.setGravity(Gravity.CENTER);
        row.addView(val, new LinearLayout.LayoutParams(dp(110), LinearLayout.LayoutParams.WRAP_CONTENT));

        SeekBar sb = new SeekBar(this);
        sb.setMax((max - min) / step);
        sb.setProgress((init - min) / step);
        sb.setFocusable(true);
        sb.setThumb(getResources().getDrawable(R.drawable.seek_thumb));
        sb.setThumbTintList(null);
        sb.setProgressDrawable(getResources().getDrawable(R.drawable.seek_progress));
        sb.setProgressTintList(null);
        sb.setPadding(dp(18), dp(12), dp(18), dp(12));
        // 遥控器停在这一行时整行翻白，投影上不会找不到光标
        sb.setOnFocusChangeListener((v, hasFocus) -> {
            row.setBackgroundResource(hasFocus ? R.drawable.row_focus : 0);
            l.setTextColor(hasFocus ? 0xFF0A1014 : 0xFFB0BEC5);
            val.setTextColor(hasFocus ? 0xFF0A1014 : 0xFFFFFFFF);
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        sp.leftMargin = dp(12);
        row.addView(sb, sp);

        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress * step;
                val.setText(fmt.text(v));
                setter.set(v);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        parent.addView(row);
    }

    private void doSave() {
        if (!mOn && !lOn) {
            Toast.makeText(this, "「小憩」和「休息」至少要开一个", Toast.LENGTH_LONG).show();
            return;
        }
        if (mOn && mDur >= mEvery) {
            Toast.makeText(this, "小憩时长不能大于等于小憩间隔", Toast.LENGTH_LONG).show();
            return;
        }
        if (lOn && lDur >= lEvery) {
            Toast.makeText(this, "休息时长不能大于等于休息间隔", Toast.LENGTH_LONG).show();
            return;
        }
        if (aOn && aEnd <= aStart) {
            Toast.makeText(this, "下午禁用的结束时间要晚于开始时间", Toast.LENGTH_LONG).show();
            return;
        }
        Config.weekdayStart = ws;
        Config.weekendStart = we;
        Config.morningEnd = me;
        Config.miniOn = mOn;
        Config.miniDur = mDur;
        Config.miniEvery = mEvery;
        Config.miniStrict = mStrict;
        Config.longOn = lOn;
        Config.longDur = lDur;
        Config.longEvery = lEvery;
        Config.longStrict = lStrict;
        Config.ovLead = ovLead;
        Config.afternoonOn = aOn;
        Config.afternoonStart = aStart;
        Config.afternoonEnd = aEnd;
        Config.showClock = showClock;
        Config.save(this);
        AppLog.log(this, "设置已保存：" + Config.summary()
                + "；工作日" + clockText(ws) + "关机，休息日" + clockText(we)
                + "关机，" + clockText(me) + "后允许开机");
        Toast.makeText(this, "已保存，立即生效", Toast.LENGTH_SHORT).show();
        finish();
    }

    /** 把任意分钟值吸附到 [min,max] 内最近的半小时档位 */
    private int snapHalfHour(int v, int min, int max) {
        if (v < min) v = min;
        if (v > max) v = max;
        int k = Math.round((v - min) / (float) STEP);
        int r = min + k * STEP;
        if (r < min) r = min;
        if (r > max) r = max;
        return r;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    interface IntSetter {
        void set(int v);
    }

    interface BoolSetter {
        void set(boolean v);
    }

    interface Fmt {
        String text(int v);
    }
}