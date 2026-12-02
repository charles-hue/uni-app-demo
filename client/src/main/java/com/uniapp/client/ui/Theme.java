package com.uniapp.client.ui;

import javafx.scene.Scene;
import javafx.scene.control.Dialog;

// One place that attaches the stylesheet and remembers whether dark mode is on.
// Dark mode is just a style class ("dark") on the scene's root node: the stylesheet
// swaps its colour variables whenever that class is present.
public class Theme {

    // Which design to use. "/style.css" is the glossy Aero look, "/modern.css" is the flat modern look.
    private static final String STYLESHEET = "/style.css";

    // Change to true to start in dark mode.
    private static boolean dark = false;

    // Safe to call more than once on the same scene.
    public static void apply(Scene scene) {
        String css = Theme.class.getResource(STYLESHEET).toExternalForm();
        if (!scene.getStylesheets().contains(css)) {
            scene.getStylesheets().add(css);
        }

        scene.getRoot().getStyleClass().remove("dark");
        if (dark) {
            scene.getRoot().getStyleClass().add("dark");
        }
    }

    // Dialogs (confirmations, the edit box) are separate windows, so they need the theme applied too.
    public static void apply(Dialog<?> dialog) {
        Scene scene = dialog.getDialogPane().getScene();
        if (scene != null) {
            apply(scene);
        }
    }

    // Flips the mode and restyles the given scene right away.
    public static void toggle(Scene scene) {
        dark = !dark;
        apply(scene);
    }

    public static boolean isDark() {
        return dark;
    }

    // Text for the switch button: it names the mode you would switch TO.
    public static String switchLabel() {
        return dark ? "☀️" : "🌙";
    }
}