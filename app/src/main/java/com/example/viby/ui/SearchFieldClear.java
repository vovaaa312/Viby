package com.example.viby.ui;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

/**
 * The cross at the end of a search field: shown while typing or while there is a query; one
 * tap clears the query and puts the keyboard away. The search key on the keyboard also hides
 * it, since results are already filtered while typing. The field's parent must be focusable
 * in touch mode, or Android hands the focus straight back to the field and reopens the keyboard.
 */
final class SearchFieldClear {

    private SearchFieldClear() {
    }

    static void attach(EditText input, View clear) {
        update(input, clear);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                update(input, clear);
            }
        });
        input.setOnFocusChangeListener((v, hasFocus) -> update(input, clear));
        clear.setOnClickListener(v -> {
            input.setText("");
            hideKeyboard(input);
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard(input);
                return true;
            }
            return false;
        });
    }

    private static void update(EditText input, View clear) {
        boolean show = input.hasFocus() || input.length() > 0;
        clear.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    static void hideKeyboard(EditText input) {
        input.clearFocus();
        InputMethodManager keyboard =
                input.getContext().getSystemService(InputMethodManager.class);
        if (keyboard != null) {
            keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
        }
    }
}
