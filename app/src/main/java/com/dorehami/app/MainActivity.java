
package com.dorehami.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.net.Uri;
import android.webkit.*;
import android.telephony.SmsManager;
import android.telephony.SubscriptionManager;
import android.telephony.SubscriptionInfo;
import android.widget.Toast;
import android.webkit.JavascriptInterface;

import java.util.List;

public class MainActivity extends Activity {

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int FILE_CHOOSER = 1001;
    private static final int SMS_PERMISSION = 2001;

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

        requestSmsPermissions();
    }

    private void requestSmsPermissions() {
        if (Build.VERSION.SDK_INT >= 23) {
            boolean sms = checkSelfPermission(Manifest.permission.SEND_SMS)
                    == PackageManager.PERMISSION_GRANTED;

            boolean phone = checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                    == PackageManager.PERMISSION_GRANTED;

            if (!sms || !phone) {
                requestPermissions(
                        new String[]{
                                Manifest.permission.SEND_SMS,
                                Manifest.permission.READ_PHONE_STATE
                        },
                        SMS_PERMISSION
                );
            }
        }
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
                        (SubscriptionManager) getSystemService(TELEPHONY_SUBSCRIPTION_SERVICE);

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
                                .append(",\"label\":\"")
                                .append(label.replace("\"", ""))
                                .append("\"}");
                    }
                }
            } catch (Exception e) {
                return "[]";
            }

            result.append("]");
            return result.toString();
        }

        @JavascriptInterface
        public void sendSms(String phone, String message, int subscriptionId) {

            runOnUiThread(() -> {

                if (Build.VERSION.SDK_INT >= 23 &&
                        checkSelfPermission(Manifest.permission.SEND_SMS)
                                != PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(MainActivity.this,
                            "مجوز ارسال پیامک داده نشده است.",
                            Toast.LENGTH_LONG).show();
                    requestSmsPermissions();
                    return;
                }

                try {
                    SmsManager smsManager;

                    if (subscriptionId >= 0) {
                        smsManager = SmsManager.getSmsManagerForSubscriptionId(
                                subscriptionId);
                    } else {
                        smsManager = SmsManager.getDefault();
                    }

                    ArrayListHelper.send(smsManager, phone, message);

                    Toast.makeText(MainActivity.this,
                            "درخواست ارسال پیامک به گوشی داده شد.",
                            Toast.LENGTH_LONG).show();

                } catch (Exception e) {
                    Toast.makeText(MainActivity.this,
                            "خطا در ارسال پیامک: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    static class ArrayListHelper {
        static void send(SmsManager manager, String phone, String message) {
            java.util.ArrayList<String> parts = manager.divideMessage(message);

            if (parts.size() > 1) {
                manager.sendMultipartTextMessage(
                        phone, null, parts, null, null);
            } else {
                manager.sendTextMessage(
                        phone, null, message, null, null);
            }
        }
    }

    @Override
    protected void onActivityResult(
            int requestCode, int resultCode, Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == FILE_CHOOSER && filePathCallback != null) {
            Uri[] result =
                    WebChromeClient.FileChooserParams.parseResult(resultCode, data);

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
