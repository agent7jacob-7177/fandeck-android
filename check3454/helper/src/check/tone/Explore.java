package check.tone;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/** A screen reader's stand-in: asks for touch exploration and speaks nothing. */
public class Explore extends AccessibilityService {
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    public void onInterrupt() {}
}
