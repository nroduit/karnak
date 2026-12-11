/*
 * Copyright (c) 2022-2026 Karnak Team and other contributors.
 *
 * This program and the accompanying materials are made available under the terms of the Eclipse
 * Public License 2.0 which is available at https://www.eclipse.org/legal/epl-2.0, or the Apache
 * License, Version 2.0 which is available at https://www.apache.org/licenses/LICENSE-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0 OR Apache-2.0
 */
package org.karnak.frontend.monitoring.component;

import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.karnak.backend.enums.TransferStatusType;
import org.weasis.core.util.annotations.Generated;

/**
 * Filter toolbar for the monitoring view: a pair of From/To date pickers for custom
 * (day-granular) ranges plus quick presets that keep hour-level precision (Last hour /
 * 24h …), a status selector and the study/series/SOP text filters. All controls feed the
 * same {@link TransferStatusFilter}; any change triggers the supplied {@code onChange}
 * callback so the tree and the dashboard reload.
 */
@Generated()
public class MonitoringFilterBar extends HorizontalLayout {

	/** Quick date-range presets. */
	public enum RangePreset {

		LAST_5_MIN("Last 5 minutes"), LAST_15_MIN("Last 15 minutes"), LAST_HOUR("Last hour"), LAST_24H("Last 24 hours"),
		TODAY("Today"), LAST_7_DAYS("Last 7 days"), LAST_15_DAYS("Last 15 days"), ALL("All"), CUSTOM("Custom");

		private final String label;

		RangePreset(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}

	}

	@Getter
	private final transient TransferStatusFilter filter = new TransferStatusFilter();

	private final transient Runnable onChange;

	private final ComboBox<RangePreset> presetComboBox = new ComboBox<>("Range");

	private final DatePicker fromPicker = new DatePicker("From");

	private final DatePicker toPicker = new DatePicker("To");

	private boolean updating;

	public MonitoringFilterBar(Runnable onChange) {
		this.onChange = onChange;

		presetComboBox.setItems(RangePreset.values());
		presetComboBox.addValueChangeListener(event -> {
			if (!updating && event.getValue() != null && event.getValue() != RangePreset.CUSTOM) {
				applyPreset(event.getValue());
				fireChange();
			}
		});

		for (DatePicker picker : List.of(fromPicker, toPicker)) {
			picker.setClearButtonVisible(true);
			// Room for a full date beside the clear and calendar buttons: at 10em it
			// overflowed and, after typing, the input stayed scrolled past its start
			picker.setWidth("12em");
			picker.addValueChangeListener(event -> onRangeEdited());
		}

		ComboBox<TransferStatusType> statusComboBox = new ComboBox<>("Status");
		statusComboBox.setItems(TransferStatusType.values());
		statusComboBox.setItemLabelGenerator(TransferStatusType::getLabel);
		statusComboBox.setValue(TransferStatusType.ALL);
		statusComboBox.addValueChangeListener(event -> {
			filter.setTransferStatusType(event.getValue() == null ? TransferStatusType.ALL : event.getValue());
			fireChange();
		});

		TextField studyUidField = new TextField("Study UID");
		configureTextFilter(studyUidField, filter::setStudyUid);
		TextField serieUidField = new TextField("Series UID");
		configureTextFilter(serieUidField, filter::setSerieUid);

		setAlignItems(Alignment.BASELINE);
		setSpacing(true);
		setWidthFull();
		add(presetComboBox, fromPicker, toPicker, statusComboBox, studyUidField, serieUidField);
		// Let the UID filters take the remaining width
		setFlexGrow(1, studyUidField, serieUidField);

		// Default to recent activity
		updating = true;
		presetComboBox.setValue(RangePreset.LAST_24H);
		updating = false;
		applyPreset(RangePreset.LAST_24H);
	}

	/**
	 * Re-evaluate the current relative preset so its window ends at the present instant.
	 * Relative presets (Last 5 minutes, Last 24 hours, …) freeze their [start, end]
	 * window when first applied, so a plain reload keeps querying the original, now-stale
	 * range and never shows activity that arrived since. The monitoring Refresh button
	 * calls this first so the range advances to "now". Custom ranges are explicit user
	 * input and left untouched.
	 */
	public void refreshRange() {
		RangePreset preset = presetComboBox.getValue();
		if (preset != null && preset != RangePreset.CUSTOM) {
			applyPreset(preset);
		}
	}

	private void configureTextFilter(TextField field, java.util.function.Consumer<String> setter) {
		field.setClearButtonVisible(true);
		field.setMinWidth("16em");
		field.setValueChangeMode(ValueChangeMode.LAZY);
		field.addValueChangeListener(event -> {
			setter.accept(StringUtils.trimToEmpty(event.getValue()));
			fireChange();
		});
	}

	/**
	 * Keep the range ordered: each calendar is bounded by the other date, and a reversed
	 * range typed by hand is flagged invalid by the picker itself.
	 */
	private void syncLimits() {
		toPicker.setMin(fromPicker.getValue());
		fromPicker.setMax(toPicker.getValue());
	}

	private void onRangeEdited() {
		syncLimits();
		if (updating) {
			return;
		}
		// Manual edit switches the preset to Custom; the date-only range maps to whole
		// days
		updating = true;
		presetComboBox.setValue(RangePreset.CUSTOM);
		updating = false;
		LocalDate start = fromPicker.getValue();
		LocalDate end = toPicker.getValue();
		if (start != null && end != null && start.isAfter(end)) {
			// Reversed range: keep the previous query until the user fixes it
			return;
		}
		filter.setStart(start == null ? null : start.atStartOfDay());
		filter.setEnd(end == null ? null : end.atTime(LocalTime.MAX));
		fireChange();
	}

	private void applyPreset(RangePreset preset) {
		LocalDateTime now = LocalDateTime.now(ZoneId.of("CET"));
		LocalDateTime start;
		LocalDateTime end;
		switch (preset) {
			case LAST_5_MIN -> {
				start = now.minusMinutes(5);
				end = now;
			}
			case LAST_15_MIN -> {
				start = now.minusMinutes(15);
				end = now;
			}
			case LAST_HOUR -> {
				start = now.minusHours(1);
				end = now;
			}
			case LAST_24H -> {
				start = now.minusHours(24);
				end = now;
			}
			case TODAY -> {
				start = now.toLocalDate().atStartOfDay();
				end = now;
			}
			case LAST_7_DAYS -> {
				start = now.minusDays(7);
				end = now;
			}
			case LAST_15_DAYS -> {
				start = now.minusDays(15);
				end = now;
			}
			default -> {
				start = null;
				end = null;
			}
		}
		updating = true;
		// Drop the cross limits first so the old range cannot flag the new one invalid,
		// then set them for the new range (also when a date did not change)
		toPicker.setMin(null);
		fromPicker.setMax(null);
		fromPicker.setValue(start == null ? null : start.toLocalDate());
		toPicker.setValue(end == null ? null : end.toLocalDate());
		syncLimits();
		updating = false;
		filter.setStart(start);
		filter.setEnd(end);
	}

	private void fireChange() {
		if (onChange != null) {
			onChange.run();
		}
	}

}
