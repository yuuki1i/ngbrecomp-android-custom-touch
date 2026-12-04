package io.github.gamboozino.ngbrecomp;

import android.content.Intent;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.provider.DocumentsContract;
import android.system.Os;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.libsdl.app.SDLActivity;

/* SDL's activity, loading the game (libmain.so, src/android_main.c) after SDL itself -- or the arcade's program
 * the game launched (libtrilogy.so, libtomoe.so: src/launch.c); and what the first start needs to install the game
 * from the player's disc image (src/android_install.c calls these): the system's file picker, which gives the app
 * the one file chosen (no storage permission), and the SD card. */
public class NgbActivity extends SDLActivity {
    private static final int PICK_DISC = 0x4E47;
    private static final int PICK_TOUCH_SKIN = 0x4E48;
    private static final int PICK_VIDEO_FILTER = 0x4E49;
    private static final int PICK_TEX_REPLACE = 0x4E4A;
    static final String EXTRA_LIB = "io.github.gamboozino.ngbrecomp.LIB";
    static final String EXTRA_ENV = "io.github.gamboozino.ngbrecomp.ENV";
    private volatile String mPicked;
    private volatile boolean mPickDone;
    private volatile String mTouchSkinPath;
    private volatile boolean mTouchSkinReady;
    private volatile String mFilterPath;
    private volatile boolean mFilterReady;

    private String mLib = "main";

    private native int nativeTouchGet(int item);
    private native String nativeTouchLayoutGet();
    private native void nativeTouchLayoutApply(String text);
    private native void nativeTouchLayoutDefaults();
    private native void nativeTouchSkinPick(int id);
    private native void nativeTouchSkinSetPath(int id, String path);
    private native int nativeVideoGet(int which);
    private native int nativeFxGet(int which);
    private native String nativeFxStats();
    private native void nativeFxSet(int which, int value);
    private native int nativeIdleHideGet();
    private native void nativeIdleHideSet(int on);
    private native void nativeTouchNudge(int id, int dx, int dy);
    private native int nativePadThemeGet();
    private native void nativePadThemeSet(int value);
    private native void nativeVideoSet(int which, int value);
    private native String nativeTextureDir();
    private native void nativeTextureRescan();
    private native int nativeTextureCount();
    private native String nativeTextureIndex();
    private native String nativeTextureTidy();
    private native void nativeTextureDirForget();
    private native String nativeVideoFilterSet(String path);
    private native String nativeVideoFilterName();
    private native void nativeTouchChange(int item, int direction);
    private native void nativeTouchActivate(int item);
    private native void nativeTouchEditorRequest();
    private native int nativeTouchGameGet(int row);
    private native String nativeTouchGameValue(int row);
    private native void nativeTouchGameChange(int row, int direction);
    private native int nativeTouchBindCount();
    private native int nativeTouchBindSlot();
    private native void nativeTouchBindSlotChange(int direction);
    private native String nativeTouchBindName(int action);
    private native String nativeTouchBindValue(int action);
    private native void nativeTouchBindCapture(int action);

    private String touchValue(int item) {
        int v = nativeTouchGet(item);
        switch (item) {
            case 1: return new String[] {"默认布局", "经典布局", "自定义布局"}[Math.max(0, Math.min(2, v))];
            case 2: return v != 0 ? "开启" : "关闭";
            case 3: return v != 0 ? "开启" : "关闭";
            case 4: {
                String[] names = {"左摇杆","右摇杆","方向键","A键","B键","X键","Y键","LB","RB","LT","RT","返回","开始","左摇杆按下","右摇杆按下","布局切换","忍法组合","风驱组合","自定义组合1","自定义组合2","自定义组合3","自定义组合4"};
                return names[Math.max(0, Math.min(names.length - 1, v))];
            }
            case 5: case 10: return v != 0 ? "开启" : "关闭";
            case 6: return v + "%";
            case 7: return v + "%";
            case 8: return new String[] {"白色","蓝色","红色","绿色","金色","紫色"}[Math.max(0, Math.min(5, v))];
            case 9: return new String[] {"圆形","方形","菱形"}[Math.max(0, Math.min(2, v))];
            default: return new String[] {"A+B","A+X","A+Y","B+X","B+Y","X+Y"}[Math.max(0, Math.min(5, v))];
        }
    }

    private void showTouchControlCenter() {
        runOnUiThread(() -> {
            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(20, 12, 20, 12);
            ScrollView scroll = new ScrollView(this);
            scroll.addView(content);
            TextView intro = new TextView(this);
            intro.setText("独立的 Android 触屏控制中心\n直接点按选项；拖动布局编辑器中的按键可移动，双指捏合可缩放。");
            intro.setTextColor(Color.WHITE);
            intro.setTextSize(15);
            intro.setPadding(8, 8, 8, 18);
            content.addView(intro);
            final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("忍者龙剑传 黑之章 · 触屏控制中心")
                .setView(scroll)
                .setNegativeButton("关闭", (d, w) -> d.dismiss())
                .create();

            String[] labels = {"布局预设","触摸震动","空白区域滑动镜头","选中控件","控件显示","控件大小","控件透明度","控件颜色","控件形状","自定义图片皮肤","忍法组合键","风驱组合键","自定义组合键 1","自定义组合键 2","自定义组合键 3","自定义组合键 4"};
            int[] items = {1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16};
            for (int n = 0; n < items.length; n++) {
                final int item = items[n];
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(4, 5, 4, 5);
                TextView label = new TextView(this);
                label.setText(labels[n]);
                label.setTextColor(Color.WHITE);
                label.setTextSize(14);
                label.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1.4f));
                Button minus = new Button(this);
                minus.setText("−");
                Button value = new Button(this);
                value.setText(touchValue(item));
                Button plus = new Button(this);
                plus.setText("+");
                Runnable refresh = () -> value.setText(touchValue(item));
                minus.setOnClickListener(v -> { nativeTouchChange(item, -1); refresh.run(); });
                plus.setOnClickListener(v -> { nativeTouchChange(item, 1); refresh.run(); });
                value.setOnClickListener(v -> { nativeTouchChange(item, 1); refresh.run(); });
                row.addView(label);
                row.addView(minus, new LinearLayout.LayoutParams(52, 48));
                row.addView(value, new LinearLayout.LayoutParams(120, 48));
                row.addView(plus, new LinearLayout.LayoutParams(52, 48));
                content.addView(row);
            }

            TextView gameHeading = new TextView(this);
            gameHeading.setText("游戏控制选项");
            gameHeading.setTextColor(Color.WHITE);
            gameHeading.setTextSize(17);
            gameHeading.setPadding(8, 18, 8, 8);
            content.addView(gameHeading);
            String[] gameLabels = {"镜头水平反转","镜头垂直反转","第一人称水平反转","启动时使用第三人称","Start + Back 快速重置","镜头灵敏度","按键提示样式"};
            for (int n = 0; n < gameLabels.length; n++) {
                final int rowId = 50 + n;
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(4, 4, 4, 4);
                TextView label = new TextView(this);
                label.setText(gameLabels[n]);
                label.setTextColor(Color.WHITE);
                label.setTextSize(14);
                label.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1.4f));
                Button minus = new Button(this);
                minus.setText("−");
                Button value = new Button(this);
                value.setText(nativeTouchGameValue(rowId));
                Button plus = new Button(this);
                plus.setText("+");
                Runnable refresh = () -> value.setText(nativeTouchGameValue(rowId));
                minus.setOnClickListener(v -> { nativeTouchGameChange(rowId, -1); refresh.run(); });
                plus.setOnClickListener(v -> { nativeTouchGameChange(rowId, 1); refresh.run(); });
                value.setOnClickListener(v -> { nativeTouchGameChange(rowId, 1); refresh.run(); });
                row.addView(label);
                row.addView(minus, new LinearLayout.LayoutParams(48, 48));
                row.addView(value, new LinearLayout.LayoutParams(116, 48));
                row.addView(plus, new LinearLayout.LayoutParams(48, 48));
                content.addView(row);
            }
            Button bindingEditor = new Button(this);
            bindingEditor.setText("打开按键映射编辑器");
            bindingEditor.setOnClickListener(v -> showTouchBindingEditor());
            content.addView(bindingEditor);

            Button editor = new Button(this);
            editor.setText("打开触屏布局编辑器");
            editor.setOnClickListener(v -> { dialog.dismiss(); nativeTouchEditorRequest(); });
            content.addView(editor);
            Button importButton = new Button(this);
            importButton.setText("导入自定义图片");
            importButton.setOnClickListener(v -> { dialog.dismiss(); nativeTouchActivate(17); });
            content.addView(importButton);
            Button add = new Button(this);
            add.setText("添加自定义组合按键");
            add.setOnClickListener(v -> { nativeTouchActivate(18); });
            content.addView(add);
            Button delete = new Button(this);
            delete.setText("删除当前选中控件");
            delete.setOnClickListener(v -> { nativeTouchActivate(19); });
            content.addView(delete);
            dialog.show();
        });
    }

    /* Started by relaunch: the library to run, and the variables the program that launched it left ("NAME=value",
     * each ended by a 0 byte, UTF-8), set before SDL loads the library and starts it. Only at that start: the activity
     * made again later (the app ended in the background and brought back) gets its first intent again, and would
     * otherwise boot as a return from the arcade or into the arcade; so not with a saved state, and taken out of the
     * intent once used. */
    @Override
    protected void onCreate(Bundle state) {
        Intent intent = getIntent();
        String lib = state == null && intent != null ? intent.getStringExtra(EXTRA_LIB) : null;
        byte[] env = state == null && intent != null ? intent.getByteArrayExtra(EXTRA_ENV) : null;
        if (lib != null && lib.matches("main|trilogy|tomoe"))
            mLib = lib;
        for (int i = 0, start = 0; env != null && i < env.length; i++) {
            if (env[i] != 0)
                continue;
            String kv = new String(env, start, i - start, StandardCharsets.UTF_8);
            start = i + 1;
            int eq = kv.indexOf('=');
            if (eq > 0) {
                try {
                    Os.setenv(kv.substring(0, eq), kv.substring(eq + 1), true);
                } catch (Exception e) {
                }
            }
        }
        if (intent != null && (intent.hasExtra(EXTRA_LIB) || intent.hasExtra(EXTRA_ENV))) {
            Intent plain = new Intent(intent);
            plain.removeExtra(EXTRA_LIB);
            plain.removeExtra(EXTRA_ENV);
            setIntent(plain);
        }
        super.onCreate(state);
        hideSystemBars();
    }

    /* The phone's own navigation bar sat under the pad, over the picture's bottom edge (user 2026-11-29): the
     * game is the whole screen, and the bars come back for a swipe from their edge. Both ways are set: the
     * insets controller (Android 11 and up, which is what the phone runs) and the old flags, because SDL
     * resets the decor view when it makes its surface and the older call alone lost the race. */
    private void hideSystemBars() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            android.view.WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(android.view.WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        getWindow().setNavigationBarColor(0x00000000);
        getWindow().setStatusBarColor(0x00000000);
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            /* The gesture pill Moto draws sits on a scrim of its own unless this is off, which read as a grey
             * bar over the picture's bottom edge (user 2026-11-29, moto edge 40 pro). */
            getWindow().setNavigationBarContrastEnforced(false);
            getWindow().setStatusBarContrastEnforced(false);
        }
        getWindow().setFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,
                             android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        View v = getWindow().getDecorView();
        v.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        v.requestLayout();   /* decorFitsSystemWindows(false) after the surface exists: re-lay it out */
        v.invalidate();
    }

    private final Runnable mKeepBarsHidden = new Runnable() {
        public void run() {
            hideSystemBars();
            getWindow().getDecorView().postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onPause() {
        getWindow().getDecorView().removeCallbacks(mKeepBarsHidden);
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();   /* (a dialog or the keyboard brings them back: put them away again) */
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        /* SDL makes its surface on its own thread just after the activity starts, and some phones put the
         * bars back whenever the window is touched: ask again for the first seconds, then keep asking once
         * every few seconds while the game runs (a call costs nothing next to a frame). */
        final View decor = getWindow().getDecorView();
        for (int i = 1; i <= 12; i++) {
            decor.postDelayed(new Runnable() {
                public void run() { hideSystemBars(); }
            }, i * 400L);
        }
        decor.removeCallbacks(mKeepBarsHidden);
        decor.postDelayed(mKeepBarsHidden, 6000L);
    }

    @Override
    protected String[] getLibraries() {
        return new String[] { "SDL2", mLib };
    }

    /* Another of the app's programs in place of this one (src/launch.c, as an exec on the desktop): the process
     * ended and the activity started again in a new one, running lib with env. A small activity in a process of
     * its own does it (NgbRelaunch): this one cannot start itself again from the process being ended. */
    public void relaunch(String lib, byte[] env) {
        Intent next = new Intent(this, NgbActivity.class);
        next.putExtra(EXTRA_LIB, lib);
        next.putExtra(EXTRA_ENV, env);
        next.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        Intent i = new Intent(this, NgbRelaunch.class);
        i.putExtra(NgbRelaunch.EXTRA_NEXT, next);
        i.putExtra(NgbRelaunch.EXTRA_PID, Process.myPid());
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    /* The system's file picker, for the disc image: pickDone() turns true when it closes, pickedPath() is then
     * the file's path, or null */
    public void pickDisc() {
        mPicked = null;
        mPickDone = false;
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            try {
                startActivityForResult(i, PICK_DISC);
            } catch (Exception e) {
                mPickDone = true;
            }
        });
    }

    private void showTouchBindingEditor() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(12, 8, 12, 8);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        TextView intro = new TextView(this);
        intro.setText("点按“捕获”后，按下要绑定的键盘按键或手柄按键；完成后点“刷新”查看结果。");
        intro.setTextColor(Color.WHITE);
        intro.setTextSize(14);
        intro.setPadding(6, 6, 6, 12);
        content.addView(intro);
        TextView slotLabel = new TextView(this);
        Button slotButton = new Button(this);
        Runnable refreshSlot = () -> {
            int slot = nativeTouchBindSlot();
            String[] slots = {"键盘 / 鼠标 1", "键盘 / 鼠标 2", "手柄"};
            slotLabel.setText("当前映射设备：" + slots[Math.max(0, Math.min(2, slot))]);
            slotButton.setText("切换映射设备");
        };
        refreshSlot.run();
        slotButton.setOnClickListener(v -> { nativeTouchBindSlotChange(1); refreshSlot.run(); });
        content.addView(slotLabel);
        content.addView(slotButton);
        final AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("按键映射编辑器")
            .setView(scroll)
            .setNegativeButton("返回", (d, w) -> d.dismiss())
            .create();
        int count = nativeTouchBindCount();
        for (int i = 0; i < count; i++) {
            final int action = i;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(2, 3, 2, 3);
            TextView name = new TextView(this);
            name.setText(nativeTouchBindName(action));
            name.setTextColor(Color.WHITE);
            name.setTextSize(13);
            name.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView current = new TextView(this);
            current.setText(nativeTouchBindValue(action));
            current.setTextColor(Color.WHITE);
            current.setTextSize(13);
            current.setGravity(Gravity.CENTER);
            Button capture = new Button(this);
            capture.setText("捕获");
            Button refresh = new Button(this);
            refresh.setText("刷新");
            capture.setOnClickListener(v -> {
                nativeTouchBindCapture(action);
                current.setText("等待输入…");
            });
            refresh.setOnClickListener(v -> current.setText(nativeTouchBindValue(action)));
            row.addView(name);
            row.addView(current, new LinearLayout.LayoutParams(92, 48));
            row.addView(capture, new LinearLayout.LayoutParams(72, 48));
            row.addView(refresh, new LinearLayout.LayoutParams(72, 48));
            content.addView(row);
        }
        dialog.show();
    }

    public void showTouchControlCenterFromNative() { showTouchControlCenter(); }

    /* The touch layout editor (TouchLayoutEditor): laid over the game's surface, so the game keeps its window
     * and the finger events go to the editor rather than the pad. Opened by the pad's layout button, by the
     * game's own Touch row and by the editor's request on the renderer's thread. */
    private TouchLayoutEditor mTouchEditor;

    /* The settings page (画面, 按键), opened by the pad's layout button: src/touch_pad.c, ngb_settings_open. */
    private NgbSettingsMenu mSettingsMenu;

    public void showSettingsMenu() {
        runOnUiThread(() -> {
            if (mSettingsMenu != null)
                return;
            mSettingsMenu = new NgbSettingsMenu(this);
            addContentView(mSettingsMenu, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        });
    }

    void settingsMenuClosed(NgbSettingsMenu menu) {
        if (mSettingsMenu == menu)
            mSettingsMenu = null;
    }

    /* The picture: brightness and gamma in per cent, tint as an index (src/d3d/hle.cpp). */
    public int getVideoValue(int which) { return nativeVideoGet(which); }
    public int getPadTheme() { return nativePadThemeGet(); }
    public void setPadTheme(int value) { nativePadThemeSet(value); }
    public void setVideoValue(int which, int value) { nativeVideoSet(which, value); }
    public int getFxValue(int which) { return nativeFxGet(which); }        /* 0 the trail, 1 the capture */
    public String fxStats() { return nativeFxStats(); }
    public void setFxValue(int which, int value) { nativeFxSet(which, value); }

    public void showTouchEditor() {
        runOnUiThread(() -> {
            if (mTouchEditor != null)
                return;
            mTouchEditor = new TouchLayoutEditor(this);
            addContentView(mTouchEditor, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        });
    }

    void editorClosed(TouchLayoutEditor editor) {
        if (mTouchEditor == editor)
            mTouchEditor = null;
    }

    /* What the editor works on: the layout as the game holds it (src/touch_pad.c). */
    public String getTouchLayout() { return nativeTouchLayoutGet(); }
    public void applyTouchLayout(String text) { nativeTouchLayoutApply(text); }
    public int getIdleHide() { return nativeIdleHideGet(); }   /* the menu's hide-when-idle switch */
    public void setIdleHide(int on) { nativeIdleHideSet(on); }
    public void nudgeTouch(int id, int dx, int dy) { nativeTouchNudge(id, dx, dy); }   /* the editor's arrows */
    public void resetTouchLayout() { nativeTouchLayoutDefaults(); }
    public void pickTouchSkinFor(int id) { nativeTouchSkinPick(id); }

    /* A picture already on the phone (one of the built-in sheets), straight to the control. */
    public void setTouchSkinPath(int id, String path) { nativeTouchSkinSetPath(id, path); }

    /* The folder the game's own textures are packed in, and a second look at it (src/d3d/gpu/texture.cpp). */
    public String texturePackPath() {
        nativeTextureDirForget();          /* (a permission given while running: work the folder out again) */
        return nativeTextureDir();
    }
    public int texturePackCount() { return nativeTextureCount(); }
    public String makeTextureIndex() { return nativeTextureIndex(); }
    public String tidyTextureFolder() { return nativeTextureTidy(); }
    public void forgetTextureDir() { nativeTextureDirForget(); }
    public void rescanTextures() { nativeTextureRescan(); }

    /* A mark of our own in the folder: if it lands there, the folder is writable and the player knows where
     * to put their PNGs. If it does not, the folder -- or the permission -- is the trouble. */
    public String writeTextureProbe() {
        String dir = texturePackPath();
        if (dir == null || dir.length() == 0) return "没有拿到贴图文件夹";
        File folder = new File(dir);
        if (!folder.exists() && !folder.mkdirs()) return "建不出文件夹：" + dir;
        File out = new File(folder, "_贴图测试.png");
        try {
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(16, 16,
                    android.graphics.Bitmap.Config.ARGB_8888);
            bmp.eraseColor(0xFFFF3B30);
            java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fos);
            fos.close();
            bmp.recycle();
            return out.exists() ? "写进去了：" + out.getAbsolutePath() : "写不进去：" + dir;
        } catch (Throwable e) {
            return "写不进去：" + e;
        }
    }

    /* Show that folder in the phone's own file browser (DocumentsUI understands this content URI). */
    public void openTextureFolder() {
        String dir = texturePackPath();
        if (dir == null || dir.length() == 0) {
            Toast.makeText(this, "还没有贴图文件夹", Toast.LENGTH_SHORT).show();
            return;
        }
        String path = dir.replace("/storage/emulated/0/", "").replace("/sdcard/", "");
        android.net.Uri uri = android.net.Uri.parse(
                "content://com.android.externalstorage.documents/document/primary%3A"
                + android.net.Uri.encode(path));
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "vnd.android.document/directory");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable e) {
            Toast.makeText(this, "打不开文件管理器，路径：" + dir, Toast.LENGTH_LONG).show();
        }
    }

    /* ---- the texture pack: shown as thumbnails, and a picture of the player's own put in one's place ---- */
    private NgbTextureBrowser mTexBrowser;
    private String mReplaceTarget;

    public void openTextureBrowser() {
        runOnUiThread(() -> {
            String dir = texturePackPath();
            if (dir == null || dir.length() == 0) {
                Toast.makeText(this, "还没有贴图文件夹：进游戏跑一段、把「导出贴图」打开", Toast.LENGTH_LONG).show();
                return;
            }
            File folder = new File(dir);
            if (!folder.exists() && !folder.mkdirs()) {
                Toast.makeText(this, "打不开贴图文件夹：" + dir, Toast.LENGTH_LONG).show();
                return;
            }
            if (mTexBrowser != null && mTexBrowser.getParent() != null)
                ((android.view.ViewGroup) mTexBrowser.getParent()).removeView(mTexBrowser);
            mTexBrowser = new NgbTextureBrowser(this, dir);
            addContentView(mTexBrowser, new android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        });
    }

    /* A replacement: pick a picture, scale it to the texture's own size, write it over the old file. */
    public void replaceTexture(String path) {
        mReplaceTarget = path;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, PICK_TEX_REPLACE);
        } catch (Throwable e) {
            Toast.makeText(this, "打不开相册", Toast.LENGTH_SHORT).show();
        }
    }

    private void writeReplacement(final android.net.Uri uri) {
        final String target = mReplaceTarget;
        if (target == null || uri == null) return;
        new Thread(() -> {
            String said;
            try {
                String name = new File(target).getName();
                int w = 0, h = 0;
                int x = name.indexOf('x'), u = name.indexOf('_');
                if (x > 0 && u > x) {
                    w = Integer.parseInt(name.substring(0, x));
                    h = Integer.parseInt(name.substring(x + 1, u));
                }
                java.io.InputStream in = getContentResolver().openInputStream(uri);
                Bitmap src = BitmapFactory.decodeStream(in);
                if (in != null) in.close();
                if (src == null) throw new IllegalStateException("读不出这张图");
                Bitmap outBmp = src;
                if (w > 0 && h > 0 && (src.getWidth() != w || src.getHeight() != h))
                    outBmp = Bitmap.createScaledBitmap(src, w, h, true);
                java.io.FileOutputStream fos = new java.io.FileOutputStream(target);
                boolean ok = outBmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                fos.close();
                if (outBmp != src) outBmp.recycle();
                src.recycle();
                said = ok ? "已换掉 " + name + "（" + w + "×" + h + "），回游戏点「重新读取贴图」"
                          : "写不进去：" + target;
            } catch (Throwable e) {
                said = "替换失败：" + e;
            }
            final String message = said;
            runOnUiThread(() -> {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                rescanTextures();
                if (mTexBrowser != null) mTexBrowser.reload();
            });
        }).start();
    }

    /* A filter the player brings: one PNG read as colour curves (src/touch_pad.c, ngb_video_curve). */
    public String videoFilterName() { return nativeVideoFilterName(); }
    public void clearVideoFilter() { nativeVideoFilterSet(null); }
    public void pickVideoFilter() {
        mFilterPath = null;
        mFilterReady = false;
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");            /* (.cube: no mime type of its own; the picker shows any file) */
            try {
                startActivityForResult(i, PICK_VIDEO_FILTER);
            } catch (Exception e) {
                mFilterReady = true;
            }
        });
    }

    /* Import a player-supplied PNG/JPEG button texture without broad storage permissions. */
    public void pickTouchSkin() {
        mTouchSkinPath = null;
        mTouchSkinReady = false;
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            try {
                startActivityForResult(i, PICK_TOUCH_SKIN);
            } catch (Exception e) {
                mTouchSkinReady = true;
            }
        });
    }

    /* Called by the native renderer after the document picker has finished copying the image. */
    public String takeTouchSkinPath() {
        if (!mTouchSkinReady)
            return null;
        mTouchSkinReady = false;
        String path = mTouchSkinPath;
        mTouchSkinPath = null;
        return path;
    }

    public boolean pickDone() {
        return mPickDone;
    }

    public String pickedPath() {
        return mPicked;
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == PICK_TOUCH_SKIN) {
            final Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
            new Thread(() -> {
                try {
                    if (uri != null) {
                        File target = new File(getFilesDir(), "ngb-touch-skin-" + System.currentTimeMillis());
                        try (InputStream in = getContentResolver().openInputStream(uri);
                             FileOutputStream out = new FileOutputStream(target)) {
                            if (in == null) throw new IllegalStateException("Unable to open selected image");
                            byte[] buffer = new byte[32768];
                            int n;
                            while ((n = in.read(buffer)) >= 0) out.write(buffer, 0, n);
                        }
                        mTouchSkinPath = target.getAbsolutePath();
                    }
                } catch (Exception e) {
                    mTouchSkinPath = null;
                } finally {
                    mTouchSkinReady = true;
                }
            }).start();
            return;
        }
        if (request == PICK_TEX_REPLACE) {
            final Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
            if (uri != null) writeReplacement(uri);
            return;
        }
        if (request == PICK_VIDEO_FILTER) {
            final Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
            new Thread(() -> {
                try {
                    if (uri != null) {
                        String name = uri.getLastPathSegment();
                        boolean png = name != null && name.toLowerCase(java.util.Locale.ROOT).endsWith(".png");
                        File target = new File(getFilesDir(), png ? "ngb-video-filter.png" : "ngb-video-filter.cube");
                        try (InputStream in = getContentResolver().openInputStream(uri);
                             FileOutputStream out = new FileOutputStream(target)) {
                            if (in == null) throw new IllegalStateException("Unable to open selected image");
                            byte[] buffer = new byte[32768];
                            int n;
                            while ((n = in.read(buffer)) >= 0) out.write(buffer, 0, n);
                        }
                        mFilterPath = target.getAbsolutePath();
                        nativeVideoFilterSet(mFilterPath);
                    }
                } catch (Exception e) {
                    mFilterPath = null;
                } finally {
                    mFilterReady = true;
                }
            }).start();
            return;
        }
        if (request == PICK_DISC) {   /* (off the UI thread: a cloud file is fetched whole when opened) */
            final Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
            new Thread(() -> {
                mPicked = uri != null ? pathOf(uri) : null;
                mPickDone = true;
            }).start();
            return;
        }
        super.onActivityResult(request, result, data);
    }

    /* The file by its path where the app can read it there; else (most often, with no storage permission) an open
     * descriptor's, /proc/self/fd/N, which the installer takes for a disc image */
    private String pathOf(Uri uri) {
        try {
            if (DocumentsContract.isDocumentUri(this, uri)) {
                String id = DocumentsContract.getDocumentId(uri);
                if ("com.android.externalstorage.documents".equals(uri.getAuthority()) && id.indexOf(':') > 0) {
                    String volume = id.substring(0, id.indexOf(':')), rel = id.substring(id.indexOf(':') + 1);
                    File f = new File("primary".equalsIgnoreCase(volume)
                                          ? Environment.getExternalStorageDirectory().getPath()
                                          : "/storage/" + volume, rel);
                    if (f.canRead())
                        return f.getPath();
                }
                if (id.startsWith("raw:") && new File(id.substring(4)).canRead())
                    return id.substring(4);
                if (id.startsWith("home:")) {   /* (the Documents folder) */
                    File f = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                                      id.substring(5));
                    if (f.canRead())
                        return f.getPath();
                }
            }
            ParcelFileDescriptor p = getContentResolver().openFileDescriptor(uri, "r");
            return p == null ? null : "/proc/self/fd/" + p.detachFd();
        } catch (Exception e) {
            return null;
        }
    }

    /* The app's own folder on a removable SD card, if one is in (no permission needed there), or null */
    /* The player's own folder on the shared storage (what a file manager, a USB cable and a phone's
     * "Android" browser all see), and the app's private one only when the phone will not let us in. */
    public String sdCardFolder() {
        if (hasAllFiles()) {
            File shared = Environment.getExternalStorageDirectory();
            if (shared != null) return shared.getPath();
        }
        File[] dirs = getExternalFilesDirs(null);
        for (int i = 1; dirs != null && i < dirs.length; i++)
            if (dirs[i] != null && Environment.isExternalStorageRemovable(dirs[i]) &&
                Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState(dirs[i])))
                return dirs[i].getPath();
        for (File dir : dirs == null ? new File[0] : dirs)
            if (dir != null && Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState(dir)))
                return dir.getPath();       /* (Android/data/<app>: no permission needed, seen over USB) */
        return null;
    }

    /* 所有文件访问: the one permission a folder outside Android/data needs on Android 11 and up. */
    public boolean hasAllFiles() {
        if (android.os.Build.VERSION.SDK_INT < 30) return true;   /* (storage was granted at install then) */
        return Environment.isExternalStorageManager();
    }

    public void askAllFiles() {
        if (android.os.Build.VERSION.SDK_INT < 30) return;
        runOnUiThread(() -> {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                         android.net.Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        });
    }
}
