#!/usr/bin/env python3
"""Writes minimal Android/AndroidX/Glide/Media3/LibretroDroid API stubs (signatures only) into ./stubs.
Used by typecheck.sh to compile the app's Kotlin on a machine without the Android SDK."""
import os, re, glob
H = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(H, "stubs", "java")
J = {
# ---------------- android.content
"android/content/Context.java": """package android.content; public abstract class Context { public static final int MODE_PRIVATE=0, MODE_MULTI_PROCESS=4; public static final String ACTIVITY_SERVICE="activity", STORAGE_SERVICE="storage"; public Object getSystemService(String n){return null;} public android.content.pm.ApplicationInfo getApplicationInfo(){return null;}
 public Context getApplicationContext(){return null;} public SharedPreferences getSharedPreferences(String n,int m){return null;}
 public android.content.res.Resources getResources(){return null;} public android.content.pm.PackageManager getPackageManager(){return null;}
 public String getPackageName(){return null;} public java.io.File getFilesDir(){return null;} public java.io.File[] getExternalFilesDirs(String t){return null;}
 public android.content.res.AssetManager getAssets(){return null;} public java.io.File getCacheDir(){return null;} public java.io.File getExternalCacheDir(){return null;}
 public ContentResolver getContentResolver(){return null;} public int checkSelfPermission(String p){return 0;} public void startActivity(Intent i){} }""",
"android/content/SharedPreferences.java": """package android.content; public interface SharedPreferences { String getString(String k,String d); boolean getBoolean(String k,boolean d); int getInt(String k,int d); boolean contains(String k); Editor edit(); java.util.Map<String, ?> getAll();
 interface Editor { Editor putString(String k,String v); Editor putBoolean(String k,boolean v); Editor putInt(String k,int v); Editor remove(String k); void apply(); boolean commit(); } }""",
"android/content/Intent.java": """package android.content;
public class Intent { public static final String ACTION_MAIN="m", ACTION_VIEW="v", ACTION_OPEN_DOCUMENT_TREE="t";
 public static final int FLAG_GRANT_READ_URI_PERMISSION=1, FLAG_GRANT_WRITE_URI_PERMISSION=2, FLAG_ACTIVITY_NO_ANIMATION=65536, FLAG_ACTIVITY_NEW_TASK=268435456;
 public Intent(){} public Intent(String a){} public Intent(String a, android.net.Uri u){} public Intent(Context c, Class<?> k){} public Intent(Intent o){}
 public Intent setClassName(String p,String c){return this;} public Intent setClass(Context c, Class<?> k){return this;} public Intent setPackage(String p){return this;}
 public android.net.Uri getData(){return null;} public Intent setData(android.net.Uri u){return this;} public Intent setDataAndType(android.net.Uri u,String t){return this;}
 public Intent addFlags(int f){return this;} public Intent putExtra(String k,String v){return this;} public Intent putExtra(String k,boolean v){return this;}
 public Intent putExtra(String k, android.os.Parcelable v){return this;} public String getStringExtra(String k){return null;} public Intent putExtra(String k,int v){return this;} public int getIntExtra(String k,int d){return d;} public boolean getBooleanExtra(String k,boolean d){return d;} }""",
"android/content/ActivityNotFoundException.java": "package android.content; public class ActivityNotFoundException extends RuntimeException {}",
"android/content/ContentResolver.java": """package android.content; public abstract class ContentResolver {
 public final java.io.OutputStream openOutputStream(android.net.Uri u, String mode) throws java.io.FileNotFoundException {return null;}
 public java.util.List<UriPermission> getPersistedUriPermissions(){return null;} public void takePersistableUriPermission(android.net.Uri u,int f){} }""",
"android/content/UriPermission.java": "package android.content; public final class UriPermission { public android.net.Uri getUri(){return null;} public boolean isWritePermission(){return false;} }",
"android/content/DialogInterface.java": "package android.content; public interface DialogInterface { interface OnClickListener { void onClick(DialogInterface d,int w); } }",
"android/content/pm/PackageManager.java": """package android.content.pm; public abstract class PackageManager { public static final int PERMISSION_GRANTED=0, GET_SIGNATURES=64;
 public PackageInfo getPackageInfo(String p,int f) throws NameNotFoundException {return null;} public boolean canRequestPackageInstalls(){return false;}
 public PackageInfo getPackageArchiveInfo(String path,int f){return null;}
 public static class NameNotFoundException extends Exception {} }""",
"android/content/pm/PackageInfo.java": "package android.content.pm; public class PackageInfo { public String packageName; public int versionCode; public Signature[] signatures; }",
"android/content/pm/Signature.java": "package android.content.pm; public class Signature { }",
"android/app/Application.java": "package android.app; public class Application extends android.content.Context { public void onCreate(){} public void onTrimMemory(int l){} public void registerActivityLifecycleCallbacks(ActivityLifecycleCallbacks c){} public interface ActivityLifecycleCallbacks { void onActivityCreated(Activity a, android.os.Bundle b); void onActivityStarted(Activity a); void onActivityResumed(Activity a); void onActivityPaused(Activity a); void onActivityStopped(Activity a); void onActivitySaveInstanceState(Activity a, android.os.Bundle b); void onActivityDestroyed(Activity a); } }",
"android/os/Debug.java": "package android.os; public class Debug { public static long getNativeHeapAllocatedSize(){return 0;} }",
"android/content/ComponentCallbacks2.java": "package android.content; public interface ComponentCallbacks2 { int TRIM_MEMORY_RUNNING_MODERATE=5, TRIM_MEMORY_RUNNING_LOW=10, TRIM_MEMORY_RUNNING_CRITICAL=15, TRIM_MEMORY_UI_HIDDEN=20; }",
"android/content/res/Resources.java": "package android.content.res; public class Resources { public int getDimensionPixelSize(int id){return 0;} public android.util.DisplayMetrics getDisplayMetrics(){return null;} }",
"android/content/res/AssetManager.java": "package android.content.res; public class AssetManager { public java.io.InputStream open(String n) throws java.io.IOException {return null;} }",
# ---------------- android.app
"android/app/Activity.java": """package android.app; import android.content.*; import android.view.*;
public class Activity extends Context { public static final int RESULT_OK=-1, RESULT_CANCELED=0;
 protected void onCreate(android.os.Bundle b){} protected void onStart(){} protected void onResume(){} protected void onPause(){} protected void onStop(){} protected void onDestroy(){}
 public void onTrimMemory(int l){} public void setContentView(int id){} public void setContentView(View v){} public <T extends View> T findViewById(int id){return null;}
 public final void runOnUiThread(Runnable r){} public boolean isFinishing(){return false;} public boolean isDestroyed(){return false;} public void finish(){} public Window getWindow(){return null;} public Intent getIntent(){return null;} public WindowManager getWindowManager(){return null;}
 public void startActivityForResult(Intent i,int c){} protected void onActivityResult(int a,int b,Intent d){}
 public void onRequestPermissionsResult(int c,String[] p,int[] g){} public final void requestPermissions(String[] p,int c){}
 public final void setResult(int r,Intent d){} public final void setResult(int r){} public boolean onKeyDown(int k, KeyEvent e){return false;} public boolean dispatchKeyEvent(KeyEvent e){return false;} public boolean dispatchGenericMotionEvent(MotionEvent e){return false;} }""",
"android/app/AlertDialog.java": """package android.app; public class AlertDialog { public void setMessage(CharSequence m){} public void dismiss(){}
 public static class Builder { public Builder(android.content.Context c,int t){} public Builder setTitle(CharSequence t){return this;} public Builder setMessage(CharSequence m){return this;}
 public Builder setCancelable(boolean b){return this;} public Builder setView(android.view.View v){return this;} public Builder setPositiveButton(CharSequence t, android.content.DialogInterface.OnClickListener l){return this;}
 public Builder setNegativeButton(CharSequence t, android.content.DialogInterface.OnClickListener l){return this;} public AlertDialog show(){return null;} } }""",
# ---------------- android.os / misc
"android/os/Bundle.java": "package android.os; public class Bundle {}",
"android/os/Parcelable.java": "package android.os; public interface Parcelable {}",
"android/os/Looper.java": "package android.os; public class Looper { public static Looper getMainLooper(){return null;} public Thread getThread(){return null;} }",
"android/util/Log.java": "package android.util; public class Log { public static int w(String t,String m){return 0;} public static int i(String t,String m){return 0;} }",
"android/os/Handler.java": """package android.os; public class Handler { public Handler(Looper l){} public final boolean post(Runnable r){return true;}
 public boolean postDelayed(Runnable r,long d){return true;} public void removeCallbacks(Runnable r){} public void removeCallbacksAndMessages(Object o){} }""",
"android/os/SystemClock.java": "package android.os; public class SystemClock { public static long uptimeMillis(){return 0;} public static long elapsedRealtime(){return 0;} }",
"android/os/Process.java": "package android.os; public class Process { public static final int THREAD_PRIORITY_BACKGROUND=10; public static void setThreadPriority(int p){} public static int myPid(){return 0;} public static void killProcess(int p){} }",
"android/os/Build.java": "package android.os; public class Build { public static final String MANUFACTURER=null, MODEL=null; public static final String[] SUPPORTED_ABIS={}; public static class VERSION { public static final int SDK_INT=0; public static final String RELEASE=null; } public static class VERSION_CODES { public static final int M=23, N=24, O=26, R=30; } }",
"android/os/Environment.java": "package android.os; public class Environment { public static java.io.File getExternalStorageDirectory(){return null;} public static boolean isExternalStorageManager(){return false;} public static java.io.File getExternalStoragePublicDirectory(String t){return null;} public static final String DIRECTORY_DOWNLOADS=\"Download\"; }",
"android/provider/Settings.java": "package android.provider; public class Settings { public static final String ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION=\"a\", ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION=\"b\", ACTION_MANAGE_UNKNOWN_APP_SOURCES=\"c\"; }",
"android/provider/DocumentsContract.java": "package android.provider; public class DocumentsContract { public static final String EXTRA_INITIAL_URI=\"i\"; public static String getTreeDocumentId(android.net.Uri u){return null;} public static String getDocumentId(android.net.Uri u){return null;} public static android.net.Uri buildDocumentUriUsingTree(android.net.Uri t,String id){return null;} public static android.net.Uri buildDocumentUri(String a,String id){return null;} }",
"android/Manifest.java": "package android; public class Manifest { public static class permission { public static final String READ_EXTERNAL_STORAGE=\"r\", WRITE_EXTERNAL_STORAGE=\"w\"; } }",
"android/R.java": "package android; public final class R { public static final class id { public static final int content=1; } public static final class style { public static final int Theme_Material_Dialog_Alert=1; } }",
"android/net/Uri.java": "package android.net; public abstract class Uri implements android.os.Parcelable { public static Uri parse(String s){return null;} public static Uri fromFile(java.io.File f){return null;} }",
"android/graphics/Typeface.java": "package android.graphics; public class Typeface {}",
"android/graphics/ColorFilter.java": "package android.graphics; public class ColorFilter {}",
"android/graphics/ColorMatrix.java": "package android.graphics; public class ColorMatrix { public void setSaturation(float s){} }",
"android/graphics/ColorMatrixColorFilter.java": "package android.graphics; public class ColorMatrixColorFilter extends ColorFilter { public ColorMatrixColorFilter(ColorMatrix m){} }",
"android/graphics/drawable/Drawable.java": "package android.graphics.drawable; public abstract class Drawable {}",
"android/database/Cursor.java": "package android.database; public interface Cursor extends java.io.Closeable { boolean moveToFirst(); String getString(int i); boolean isNull(int i); void close(); }",
"android/database/sqlite/SQLiteDatabase.java": """package android.database.sqlite; public class SQLiteDatabase { public static final int OPEN_READONLY=1, NO_LOCALIZED_COLLATORS=16;
 public static SQLiteDatabase openDatabase(String p, Object f, int flags){return null;} public android.database.Cursor rawQuery(String sql, String[] args){return null;} public void close(){} }""",
"android/opengl/GLSurfaceView.java": "package android.opengl; public class GLSurfaceView extends android.view.SurfaceView {}",
"android/view/SurfaceView.java": "package android.view; public class SurfaceView extends View { public SurfaceHolder getHolder(){return null;} }",
"android/view/SurfaceHolder.java": "package android.view; public interface SurfaceHolder { void setFixedSize(int w, int h); }",
"android/view/Display.java": "package android.view; public class Display { public void getRealMetrics(android.util.DisplayMetrics m){} public Mode getMode(){return null;} public Mode[] getSupportedModes(){return null;} public static class Mode { public int getModeId(){return 0;} public int getPhysicalWidth(){return 0;} public int getPhysicalHeight(){return 0;} public float getRefreshRate(){return 0;} } }",
"android/util/DisplayMetrics.java": "package android.util; public class DisplayMetrics { public int widthPixels, heightPixels; public float density; }",
# ---------------- android.view / widget
"android/view/View.java": """package android.view;
public class View { public static final int VISIBLE=0, INVISIBLE=4, GONE=8, SYSTEM_UI_FLAG_FULLSCREEN=4, SYSTEM_UI_FLAG_HIDE_NAVIGATION=2, SYSTEM_UI_FLAG_IMMERSIVE_STICKY=4096, SYSTEM_UI_FLAG_LAYOUT_STABLE=256;
 public interface OnLayoutChangeListener { void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob); }
 public interface OnClickListener { void onClick(View v); } public void setOnClickListener(OnClickListener l){} public boolean isSelected(){return false;} public void setSelected(boolean s){}
 public android.content.Context getContext(){return null;} public int getVisibility(){return 0;} public void setVisibility(int v){}
 public boolean post(Runnable r){return true;} public boolean postDelayed(Runnable r,long d){return true;} public void setPadding(int a,int b,int c,int d){}
 public float getScaleX(){return 0;} public void setScaleX(float f){} public float getScaleY(){return 0;} public void setScaleY(float f){}
 public float getAlpha(){return 0;} public void setAlpha(float f){} public float getTranslationZ(){return 0;} public void setTranslationZ(float f){}
 public Object getTag(){return null;} public void setTag(Object o){} public void addOnLayoutChangeListener(OnLayoutChangeListener l){}
 public boolean requestFocus(){return true;} public boolean isFocusable(){return false;} public void setFocusable(boolean b){} public <T extends View> T findViewById(int id){return null;}
 public android.content.res.Resources getResources(){return null;} public ViewGroup.LayoutParams getLayoutParams(){return null;} public void setLayoutParams(ViewGroup.LayoutParams p){} public boolean getClipToOutline(){return false;} public void setClipToOutline(boolean b){}
 public int getSystemUiVisibility(){return 0;} public void setSystemUiVisibility(int v){} public void setBackgroundColor(int c){} }""",
"android/view/ViewGroup.java": "package android.view; public class ViewGroup extends View { public static class LayoutParams { public LayoutParams(){} public LayoutParams(int w,int h){} } public int getChildCount(){return 0;} public View getChildAt(int i){return null;} public void removeView(View v){} }",
"android/view/Window.java": "package android.view; public class Window { public void addFlags(int f){} public void clearFlags(int f){} public View getDecorView(){return null;} public WindowManager.LayoutParams getAttributes(){return null;} public void setAttributes(WindowManager.LayoutParams a){} }",
"android/view/WindowManager.java": "package android.view; public interface WindowManager { Display getDefaultDisplay(); class LayoutParams { public static final int FLAG_KEEP_SCREEN_ON=128; public int preferredDisplayModeId; } }",
"android/view/Gravity.java": "package android.view; public class Gravity { public static final int CENTER=17; }",
"android/view/InputDevice.java": "package android.view; public class InputDevice { public int getControllerNumber(){return 0;} public int getSources(){return 0;} public boolean isVirtual(){return false;} public int getId(){return 0;} public String getName(){return null;} public int getVendorId(){return 0;} public int getProductId(){return 0;} public java.util.List<MotionRange> getMotionRanges(){return null;} public static class MotionRange { public int getAxis(){return 0;} } public boolean[] hasKeys(int... k){return null;} public static int[] getDeviceIds(){return null;} public static InputDevice getDevice(int id){return null;} public static final int SOURCE_JOYSTICK=16777232, SOURCE_GAMEPAD=1025; }",
"android/view/MotionEvent.java": "package android.view; public class MotionEvent { public InputDevice getDevice(){return null;} public int getDeviceId(){return 0;} public int getSource(){return 0;} public float getAxisValue(int a){return 0;} public static String axisToString(int a){return null;} public static final int AXIS_X=0,AXIS_Y=1,AXIS_Z=11,AXIS_RZ=14,AXIS_HAT_X=15,AXIS_HAT_Y=16,AXIS_LTRIGGER=17,AXIS_RTRIGGER=18,AXIS_GAS=22,AXIS_BRAKE=23; }",
"android/view/TextureView.java": "package android.view; public class TextureView extends View {}",
"android/view/LayoutInflater.java": "package android.view; public class LayoutInflater { public static LayoutInflater from(android.content.Context c){return null;} public View inflate(int r, ViewGroup p, boolean a){return null;} }",
"android/view/KeyEvent.java": """package android.view; public class KeyEvent { public static final int KEYCODE_UNKNOWN=0; public static boolean isGamepadButton(int k){return false;} public int getRepeatCount(){return 0;} public int getAction(){return 0;} public int getKeyCode(){return 0;} public int getDeviceId(){return 0;} public InputDevice getDevice(){return null;}
 public static final int ACTION_DOWN=0, ACTION_UP=1, KEYCODE_DPAD_UP=19,KEYCODE_DPAD_DOWN=20,KEYCODE_DPAD_LEFT=21,KEYCODE_DPAD_RIGHT=22,KEYCODE_DPAD_CENTER=23,KEYCODE_ENTER=66,
 KEYCODE_NUMPAD_ENTER=160,KEYCODE_BUTTON_A=96,KEYCODE_BUTTON_B=97,KEYCODE_BUTTON_X=99,KEYCODE_BUTTON_Y=100,KEYCODE_BUTTON_L2=104,KEYCODE_BUTTON_R2=105,KEYCODE_BUTTON_THUMBL=106,KEYCODE_BUTTON_THUMBR=107,KEYCODE_BUTTON_L1=102,KEYCODE_BUTTON_R1=103,KEYCODE_PAGE_UP=92,KEYCODE_PAGE_DOWN=93,
 KEYCODE_BACK=4,KEYCODE_ESCAPE=111,KEYCODE_MENU=82,KEYCODE_BUTTON_START=108,KEYCODE_BUTTON_SELECT=109,KEYCODE_BUTTON_MODE=110,KEYCODE_SETTINGS=176; }""",
"android/widget/TextView.java": """package android.widget; public class TextView extends android.view.View { public TextView(){} public TextView(android.content.Context c){}
 public CharSequence getText(){return null;} public final void setText(CharSequence c){} public void setTextColor(int c){} public float getTextSize(){return 0;} public void setTextSize(float s){}
 public int getGravity(){return 0;} public void setGravity(int g){} public void setTypeface(android.graphics.Typeface t){} public android.graphics.Typeface getTypeface(){return null;} }""",
"android/widget/ImageView.java": "package android.widget; public class ImageView extends android.view.View { public void setImageDrawable(android.graphics.drawable.Drawable d){} public android.graphics.ColorFilter getColorFilter(){return null;} public void setColorFilter(android.graphics.ColorFilter f){} }",
"android/widget/FrameLayout.java": """package android.widget; public class FrameLayout extends android.view.ViewGroup { public FrameLayout(android.content.Context c){}
 public void addView(android.view.View v, android.view.ViewGroup.LayoutParams p){}
 public static class LayoutParams extends android.view.ViewGroup.LayoutParams { public static final int WRAP_CONTENT=-2, MATCH_PARENT=-1; public LayoutParams(int w,int h,int g){} } }""",
"android/widget/LinearLayout.java": """package android.widget; public class LinearLayout extends android.view.ViewGroup { public LinearLayout(android.content.Context c){}
 public static final int VERTICAL=1, HORIZONTAL=0; public void setOrientation(int o){} public int getOrientation(){return 0;} public void setGravity(int g){} public int getGravity(){return 0;}
 public void addView(android.view.View v){} }""",
"android/widget/Toast.java": "package android.widget; public class Toast { public static final int LENGTH_SHORT=0, LENGTH_LONG=1; public static Toast makeText(android.content.Context c, CharSequence t, int d){return null;} public void show(){} }",
"android/widget/Adapter.java": "package android.widget; public interface Adapter {}",
"android/widget/ListAdapter.java": "package android.widget; public interface ListAdapter extends Adapter {}",
"android/widget/BaseAdapter.java": "package android.widget; public abstract class BaseAdapter implements ListAdapter { public abstract int getCount(); public abstract Object getItem(int p); public abstract long getItemId(int p); public int getViewTypeCount(){return 1;} public int getItemViewType(int p){return 0;} public boolean areAllItemsEnabled(){return true;} public boolean isEnabled(int p){return true;} public abstract android.view.View getView(int p, android.view.View c, android.view.ViewGroup g); public void notifyDataSetChanged(){} }",
"android/widget/AdapterView.java": """package android.widget; public abstract class AdapterView<T extends Adapter> extends android.view.ViewGroup {
 public interface OnItemClickListener { void onItemClick(AdapterView<?> p, android.view.View v, int pos, long id); }
 public void setOnItemClickListener(OnItemClickListener l){} public int getSelectedItemPosition(){return 0;} public abstract void setSelection(int p); public abstract void setAdapter(T a); public abstract T getAdapter(); }""",
"android/widget/ListView.java": "package android.widget; public class ListView extends AdapterView<ListAdapter> { public void setSelection(int p){} public void setAdapter(ListAdapter a){} public ListAdapter getAdapter(){return null;} }",
"android/widget/ArrayAdapter.java": """package android.widget; public class ArrayAdapter<T> implements ListAdapter { public ArrayAdapter(android.content.Context c, int r, java.util.List<T> l){}
 public android.view.View getView(int p, android.view.View c, android.view.ViewGroup g){return null;} public void clear(){} public void addAll(java.util.Collection<? extends T> c){} }""",

"android/app/ActivityManager.java": "package android.app; public class ActivityManager { public android.content.pm.ConfigurationInfo getDeviceConfigurationInfo(){return null;} public boolean isLowRamDevice(){return false;} public int getMemoryClass(){return 0;} public void getMemoryInfo(MemoryInfo m){} public static class MemoryInfo { public long availMem, totalMem, threshold; public boolean lowMemory; } }",
"android/content/pm/ApplicationInfo.java": "package android.content.pm; public class ApplicationInfo { public String nativeLibraryDir; }",
"android/content/pm/ConfigurationInfo.java": "package android.content.pm; public class ConfigurationInfo { public int reqGlEsVersion; }",
"android/os/storage/StorageManager.java": "package android.os.storage; public class StorageManager { public StorageVolume getStorageVolume(java.io.File f){return null;} }",
"android/os/storage/StorageVolume.java": "package android.os.storage; public class StorageVolume { public String getDescription(android.content.Context c){return null;} public boolean isRemovable(){return false;} public boolean isPrimary(){return false;} }",
"android/widget/EditText.java": "package android.widget; public class EditText extends TextView { public EditText(android.content.Context c){} public void setSelectAllOnFocus(boolean b){} public void setSingleLine(boolean b){} public void setHint(CharSequence h){} }",
# ---------------- androidx
"androidx/annotation/NonNull.java": "package androidx.annotation; public @interface NonNull {}",
"androidx/annotation/Nullable.java": "package androidx.annotation; public @interface Nullable {}",
"androidx/core/content/res/ResourcesCompat.java": "package androidx.core.content.res; public class ResourcesCompat { public static android.graphics.Typeface getFont(android.content.Context c,int id){return null;} }",
"androidx/core/content/FileProvider.java": "package androidx.core.content; public class FileProvider { public static android.net.Uri getUriForFile(android.content.Context c,String a,java.io.File f){return null;} }",
"androidx/documentfile/provider/DocumentFile.java": """package androidx.documentfile.provider; public abstract class DocumentFile {
 public static DocumentFile fromTreeUri(android.content.Context c, android.net.Uri u){return null;}
 public abstract DocumentFile findFile(String n); public abstract boolean isDirectory(); public abstract DocumentFile createDirectory(String n);
 public abstract DocumentFile createFile(String mime,String n); public abstract boolean delete(); public abstract boolean renameTo(String n); public abstract boolean canWrite(); public abstract boolean exists(); public abstract String getName(); public abstract DocumentFile[] listFiles(); public abstract android.net.Uri getUri(); }""",
"androidx/lifecycle/LifecycleObserver.java": "package androidx.lifecycle; public interface LifecycleObserver {}",
"androidx/recyclerview/widget/RecyclerView.java": """package androidx.recyclerview.widget;
public class RecyclerView extends android.view.ViewGroup {
 public abstract static class LayoutManager {} public abstract static class ItemAnimator {}
 public static class LayoutParams extends android.view.ViewGroup.LayoutParams { public LayoutParams(int w,int h){} }
 public void setLayoutManager(LayoutManager l){} public LayoutManager getLayoutManager(){return null;}
 public void setItemAnimator(ItemAnimator a){} public ItemAnimator getItemAnimator(){return null;} public void setHasFixedSize(boolean b){}
 public void setAdapter(Adapter a){} public Adapter getAdapter(){return null;}
 public abstract static class ViewHolder { public final android.view.View itemView; public ViewHolder(android.view.View v){itemView=v;} public final int getBindingAdapterPosition(){return 0;} }
 public abstract static class Adapter<VH extends ViewHolder> {
  public abstract VH onCreateViewHolder(android.view.ViewGroup p,int t); public abstract void onBindViewHolder(VH h,int p);
  public void onBindViewHolder(VH h,int p, java.util.List<Object> payloads){} public abstract int getItemCount(); public void onViewRecycled(VH h){}
  public final void notifyDataSetChanged(){} public final void notifyItemChanged(int p, Object payload){} } }""",
"androidx/recyclerview/widget/LinearLayoutManager.java": "package androidx.recyclerview.widget; public class LinearLayoutManager extends RecyclerView.LayoutManager { public static final int HORIZONTAL=0, VERTICAL=1; public LinearLayoutManager(android.content.Context c){} public LinearLayoutManager(android.content.Context c,int o,boolean r){} public void scrollToPositionWithOffset(int p,int o){} }",
"androidx/media3/common/MediaItem.java": "package androidx.media3.common; public class MediaItem { public static MediaItem fromUri(android.net.Uri u){return null;} }",
"androidx/media3/common/Player.java": """package androidx.media3.common; public interface Player { int REPEAT_MODE_ONE=1; interface Listener { default void onRenderedFirstFrame(){} }
 void setVideoTextureView(android.view.TextureView v); void setVolume(float v); float getVolume(); void setRepeatMode(int m); int getRepeatMode();
 void addListener(Listener l); void setMediaItem(MediaItem m); void prepare(); void setPlayWhenReady(boolean b); boolean getPlayWhenReady(); void stop(); void clearMediaItems(); void release(); }""",
"androidx/media3/exoplayer/ExoPlayer.java": "package androidx.media3.exoplayer; public interface ExoPlayer extends androidx.media3.common.Player { final class Builder { public Builder(android.content.Context c){} public ExoPlayer build(){return null;} } }",
# ---------------- glide
"com/bumptech/glide/MemoryCategory.java": "package com.bumptech.glide; public enum MemoryCategory { LOW, NORMAL }",
"com/bumptech/glide/Glide.java": """package com.bumptech.glide; public class Glide { public static Glide get(android.content.Context c){return null;}
 public MemoryCategory setMemoryCategory(MemoryCategory m){return m;} public void trimMemory(int l){} public void clearMemory(){}
 public static RequestManager with(android.content.Context c){return null;} public static RequestManager with(android.app.Activity a){return null;} public static RequestManager with(android.view.View v){return null;} }""",
"com/bumptech/glide/RequestManager.java": "package com.bumptech.glide; public class RequestManager { public RequestBuilder<android.graphics.drawable.Drawable> load(Object o){return null;} public void clear(android.view.View v){} }",
"com/bumptech/glide/RequestBuilder.java": """package com.bumptech.glide; public class RequestBuilder<T> {
 public RequestBuilder<T> format(com.bumptech.glide.load.DecodeFormat f){return this;} public RequestBuilder<T> override(int w,int h){return this;}
 public RequestBuilder<T> centerCrop(){return this;} public RequestBuilder<T> fitCenter(){return this;} public RequestBuilder<T> dontAnimate(){return this;}
 public RequestBuilder<T> listener(com.bumptech.glide.request.RequestListener<T> l){return this;}
 public com.bumptech.glide.request.target.ViewTarget<android.widget.ImageView,T> into(android.widget.ImageView v){return null;}
 public com.bumptech.glide.request.target.Target<T> preload(int w,int h){return null;} }""",
"com/bumptech/glide/load/DecodeFormat.java": "package com.bumptech.glide.load; public enum DecodeFormat { PREFER_RGB_565, PREFER_ARGB_8888 }",
"com/bumptech/glide/load/DataSource.java": "package com.bumptech.glide.load; public enum DataSource { LOCAL }",
"com/bumptech/glide/load/engine/GlideException.java": "package com.bumptech.glide.load.engine; public class GlideException extends Exception {}",
"com/bumptech/glide/request/target/Target.java": "package com.bumptech.glide.request.target; public interface Target<R> {}",
"com/bumptech/glide/request/target/ViewTarget.java": "package com.bumptech.glide.request.target; public abstract class ViewTarget<T extends android.view.View, Z> implements Target<Z> {}",
"com/bumptech/glide/request/RequestListener.java": """package com.bumptech.glide.request; import androidx.annotation.*; import com.bumptech.glide.request.target.Target;
public interface RequestListener<R> {
 boolean onLoadFailed(@Nullable com.bumptech.glide.load.engine.GlideException e, @Nullable Object model, @NonNull Target<R> target, boolean isFirstResource);
 boolean onResourceReady(@NonNull R resource, @NonNull Object model, Target<R> target, @NonNull com.bumptech.glide.load.DataSource dataSource, boolean isFirstResource); }""",
"com/swordfish/libretrodroid/ShaderConfig.java": "package com.swordfish.libretrodroid; public interface ShaderConfig { ShaderConfig Sharp = null; ShaderConfig Default = null; ShaderConfig CRT = null; ShaderConfig LCD = null; }",
}
KT = {
"LibretroDroid.kt": """package com.swordfish.libretrodroid
import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
class GLRetroViewData(context: Context) {
    var coreFilePath: String? = null; var gameFilePath: String? = null; var gameFileBytes: ByteArray? = null; var variables: Array<Variable> = arrayOf()
    var systemDirectory: String = ""; var savesDirectory: String = ""
    var saveRAMState: ByteArray? = null; var shader: ShaderConfig = ShaderConfig.Sharp
    var rumbleEventsEnabled: Boolean = true; var preferLowLatencyAudio: Boolean = true
 var skipDuplicateFrames: Boolean = false
}
data class Variable(val key: String? = null, val value: String? = null, val description: String? = null)
class GLRetroView(context: Context, private val data: GLRetroViewData) : android.opengl.GLSurfaceView(), androidx.lifecycle.LifecycleObserver {
    fun sendKeyEvent(action: Int, keyCode: Int, port: Int = 0) {}
    fun sendMotionEvent(source: Int, xAxis: Float, yAxis: Float, port: Int = 0) {}
    fun setControllerType(port: Int, type: Int) {}
    fun queueEvent(r: Runnable) {}
    companion object { const val MOTION_SOURCE_DPAD = 0; const val MOTION_SOURCE_ANALOG_LEFT = 1; const val MOTION_SOURCE_ANALOG_RIGHT = 2 }
    fun serializeState(useEmulationThread: Boolean = true): ByteArray = ByteArray(0)
    fun unserializeState(data: ByteArray, useEmulationThread: Boolean = true): Boolean = true
    fun serializeSRAM(useEmulationThread: Boolean = true): ByteArray = ByteArray(0)
    fun reset(useEmulationThread: Boolean = true) {}
    fun getGLRetroEvents(): Flow<GLRetroEvents> = emptyFlow()
    fun getGLRetroErrors(): Flow<Int> = emptyFlow()
    sealed class GLRetroEvents { object FrameRendered : GLRetroEvents(); object SurfaceCreated : GLRetroEvents() }
}
""",
"Lifecycle.kt": """package androidx.lifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.GlobalScope
val LifecycleOwner.lifecycleScope: CoroutineScope get() = GlobalScope
// Kotlin like the real androidx 2.8 (properties, not Java getters).
abstract class Lifecycle {
    abstract fun addObserver(observer: LifecycleObserver)
    abstract val currentState: State
    enum class State { DESTROYED, INITIALIZED, CREATED, STARTED, RESUMED; fun isAtLeast(state: State) = this >= state }
    enum class Event { ON_CREATE, ON_START, ON_RESUME, ON_PAUSE, ON_STOP, ON_DESTROY, ON_ANY }
}
interface LifecycleOwner { val lifecycle: Lifecycle }
interface LifecycleEventObserver : LifecycleObserver { fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) }
open class LifecycleRegistry(owner: LifecycleOwner) : Lifecycle() {
    override fun addObserver(observer: LifecycleObserver) {}
    override var currentState: State = State.INITIALIZED
}
""",
"ComponentActivity.kt": """package androidx.activity
open class ComponentActivity : android.app.Activity(), androidx.lifecycle.LifecycleOwner {
    override val lifecycle: androidx.lifecycle.Lifecycle get() = androidx.lifecycle.LifecycleRegistry(this)
}
""",
}

def r_class():
    app = os.path.abspath(os.path.join(H, "..", "..", "app", "src", "main"))
    res = os.path.join(app, "res")
    ids = set()
    for f in glob.glob(res + "/layout/*.xml"):
        ids |= set(re.findall(r'@\+id/(\w+)', open(f).read()))
    lay = [os.path.basename(f)[:-4] for f in glob.glob(res + "/layout/*.xml")]
    fonts = [os.path.splitext(os.path.basename(f))[0] for f in glob.glob(res + "/font/*")]
    dim = re.findall(r'dimen name="(\w+)"', open(res + "/values/dimens.xml").read())
    def cls(n, xs): return f" public static final class {n} {{ " + " ".join(f"public static final int {x}=1;" for x in sorted(xs)) + " }"
    gradle = open(os.path.join(app, "..", "..", "build.gradle.kts")).read()
    vname = re.search(r'versionName = "([^"]+)"', gradle).group(1)
    vcode = re.search(r'versionCode = (\d+)', gradle).group(1)
    return {
        "com/chombb/retroflix/R.java": "package com.chombb.retroflix; public final class R {" + cls("id", ids) + cls("layout", lay) + cls("font", fonts) + cls("dimen", dim) + "}",
        "com/chombb/retroflix/BuildConfig.java": f'package com.chombb.retroflix; public final class BuildConfig {{ public static final String VERSION_NAME="{vname}"; public static final int VERSION_CODE={vcode}; }}',
    }

if __name__ == "__main__":
    J.update(r_class())
    for p, c in J.items():
        f = os.path.join(OUT, p); os.makedirs(os.path.dirname(f), exist_ok=True); open(f, "w").write(c)
    kd = os.path.join(H, "stubs", "kt"); os.makedirs(kd, exist_ok=True)
    for p, c in KT.items(): open(os.path.join(kd, p), "w").write(c)
    print(f"{len(J)} java + {len(KT)} kotlin stubs")
