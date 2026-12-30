package com.dorehami.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.net.Uri;
import android.webkit.*;
import android.telephony.SmsManager;
import android.telephony.SubscriptionManager;
import android.telephony.SubscriptionInfo;
import android.widget.Toast;
import android.webkit.JavascriptInterface;

import org.json.JSONObject;
import java.util.List;
import java.util.ArrayList;

public class MainActivity extends Activity {

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    private static final int FILE_CHOOSER = 1001;
    private static final int SMS_PERMISSION = 2001;

    private String pendingPhone;
    private String pendingMessage;
    private int pendingSubscriptionId = -1;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        webView = findViewById(R.id.webView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setSupportZoom(false);

        webView.setWebViewClient(new WebViewClient());

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params) {

                if (filePathCallback != null)
                    filePathCallback.onReceiveValue(null);

                filePathCallback = callback;

                Intent intent = params.createIntent();

                try {
                    startActivityForResult(intent, FILE_CHOOSER);
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }

                return true;
            }
        });

        webView.loadUrl("file:///android_asset/index.html");
    }

    public class AndroidBridge {

        @JavascriptInterface
        public String getSubscriptions() {

            StringBuilder result = new StringBuilder("[");

            try {
                if (Build.VERSION.SDK_INT >= 23 &&
                        checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                                != PackageManager.PERMISSION_GRANTED) {
                    return "[]";
                }

                SubscriptionManager manager =
                        (SubscriptionManager) getSystemService(
                                TELEPHONY_SUBSCRIPTION_SERVICE);

                if (manager == null) return "[]";

                List<SubscriptionInfo> list =
                        manager.getActiveSubscriptionInfoList();

                if (list != null) {
                    for (int i = 0; i < list.size(); i++) {

                        SubscriptionInfo info = list.get(i);

                        if (i > 0) result.append(",");

                        String label = info.getCarrierName() == null
                                ? "سیم‌کارت " + (i + 1)
                                : info.getCarrierName().toString();

                        result.append("{\"id\":")
                                .append(info.getSubscriptionId())
                                .append(",\"label\":")
                                .append(JSONObject.quote(label))
                                .append("}");
                    }
                }

            } catch (Exception e) {
                return "[]";
            }

            result.append("]");
            return result.toString();
        }

        @JavascriptInterface
        public void sendSms(
                String phone,
                String message,
                int subscriptionId) {

            runOnUiThread(() -> {

                pendingPhone = phone;
                pendingMessage = message;
                pendingSubscriptionId = subscriptionId;

                if (phone == null || phone.trim().isEmpty()
                        || message == null || message.trim().isEmpty()) {

                    Toast.makeText(MainActivity.this,
                            "شماره و متن پیامک لازم است.",
                            Toast.LENGTH_LONG).show();
                    return;
                }

                if (Build.VERSION.SDK_INT >= 23 &&
                        checkSelfPermission(Manifest.permission.SEND_SMS)
                                != PackageManager.PERMISSION_GRANTED) {

                    requestPermissions(
                            new String[]{
                                    Manifest.permission.SEND_SMS
                            },
                            SMS_PERMISSION
                    );

                    return;
                }

                sendPendingSms();
            });
        }

        // بازکردن گفت‌وگوی مخاطب در بله و کپی متن یادآوری
        @JavascriptInterface
        public void openBale(String username, String message) {

            runOnUiThread(() -> {

                if (username == null || username.trim().isEmpty()
                        || message == null || message.trim().isEmpty()) {

                    Toast.makeText(MainActivity.this,
                            "اطلاعات مخاطب یا متن پیام کامل نیست.",
                            Toast.LENGTH_LONG).show();
                    return;
                }

                try {

                    ClipboardManager clipboard =
                            (ClipboardManager) getSystemService(
                                    CLIPBOARD_SERVICE);

                    ClipData clip = ClipData.newPlainText(
                            "متن یادآوری دورهمی",
                            message
                    );

                    clipboard.setPrimaryClip(clip);

                    String cleanUsername = username.trim().replace("@", "");

                    Intent intent = new Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://ble.ir/" + cleanUsername)
                    );

                    startActivity(intent);

                    Toast.makeText(MainActivity.this,
                            "متن پیام کپی شد؛ در بله جای‌گذاری کنید.",
                            Toast.LENGTH_LONG).show();

                } catch (Exception e) {

                    Toast.makeText(MainActivity.this,
                            "خطا در باز کردن گفت‌وگوی بله",
                            Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    private void sendPendingSms() {

        if (pendingPhone == null || pendingMessage == null) return;

        try {

            SmsManager smsManager;

            if (Build.VERSION.SDK_INT >= 22 &&
                    pendingSubscriptionId >= 0) {

                smsManager = SmsManager.getSmsManagerForSubscriptionId(
                        pendingSubscriptionId);

            } else {
                smsManager = SmsManager.getDefault();
            }

            ArrayList<String> parts =
                    smsManager.divideMessage(pendingMessage);

            if (parts.size() > 1) {

                smsManager.sendMultipartTextMessage(
                        pendingPhone,
                        null,
                        parts,
                        null,
                        null
                );

            } else {

                smsManager.sendTextMessage(
                        pendingPhone,
                        null,
                        pendingMessage,
                        null,
                        null
                );
            }

            Toast.makeText(this,
                    "درخواست ارسال پیامک ثبت شد.",
                    Toast.LENGTH_LONG).show();

        } catch (Exception e) {

            Toast.makeText(this,
                    "خطا در ارسال پیامک: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }

        pendingPhone = null;
        pendingMessage = null;
        pendingSubscriptionId = -1;
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults);

        if (requestCode == SMS_PERMISSION) {

            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {

                sendPendingSms();

            } else {

                pendingPhone = null;
                pendingMessage = null;
                pendingSubscriptionId = -1;

                Toast.makeText(this,
                        "مجوز ارسال پیامک داده نشد.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == FILE_CHOOSER &&
                filePathCallback != null) {

            Uri[] result =
                    WebChromeClient.FileChooserParams.parseResult(
                            resultCode, data);

            filePathCallback.onReceiveValue(result);
            filePathCallback = null;
        }
    }

    @Override
    public void onBackPressed() {

        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
