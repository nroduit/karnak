/*
 * Copyright (c) 2020-2026 Karnak Team and other contributors.
 *
 * This program and the accompanying materials are made available under the terms of the Eclipse
 * Public License 2.0 which is available at https://www.eclipse.org/legal/epl-2.0, or the Apache
 * License, Version 2.0 which is available at https://www.apache.org/licenses/LICENSE-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0 OR Apache-2.0
 */
package org.karnak.frontend.util;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.checkbox.Switch;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import org.weasis.core.util.annotations.Generated;

@Generated()
public class ThemeSwitch extends HorizontalLayout {

	private final Switch darkModeSwitch;

	private static final String THEME_COLOR_KEY = "theme-variant";

	// Aura selects light/dark via the CSS color-scheme property (light-dark()), not the
	// Lumo "theme" attribute. These are the stored and applied color-scheme values.
	private static final String DARK = "dark";

	private static final String LIGHT = "light";

	public ThemeSwitch() {
		Icon moonIcon = new Icon(VaadinIcon.MOON_O);
		Icon sunIcon = new Icon(VaadinIcon.SUN_O);
		darkModeSwitch = new Switch();

		// read local storage theme
		UI.getCurrent()
			.getPage()
			.executeJs("return localStorage.getItem($0)", THEME_COLOR_KEY)
			.then(String.class, themeColor -> {
				if (DARK.equals(themeColor)) {
					darkModeSwitch.setValue(true);
				}
				else if (LIGHT.equals(themeColor)) {
					darkModeSwitch.setValue(false);
				}
			});

		darkModeSwitch.addValueChangeListener(event -> {
			String colorScheme = Boolean.TRUE.equals(event.getValue()) ? DARK : LIGHT;
			UI.getCurrent().getPage().executeJs("document.documentElement.style.colorScheme = $0", colorScheme);
			UI.getCurrent().getPage().executeJs("localStorage.setItem($0, $1)", THEME_COLOR_KEY, colorScheme);
		});
		add(sunIcon, darkModeSwitch, moonIcon);
	}

}
