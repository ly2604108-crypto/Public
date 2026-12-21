package com.ibrahim.jax.services

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class JaxAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // يُفعّل يدوياً من الإعدادات عند الحاجة لتنفيذ خطوات تفاعلية بموافقة المستخدم
    }
    override fun onInterrupt() {}
}
