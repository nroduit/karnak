/*
 * Copyright (c) 2026 Karnak Team and other contributors.
 *
 * This program and the accompanying materials are made available under the terms of the Eclipse
 * Public License 2.0 which is available at https://www.eclipse.org/legal/epl-2.0, or the Apache
 * License, Version 2.0 which is available at https://www.apache.org/licenses/LICENSE-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0 OR Apache-2.0
 */
package org.karnak.frontend.monitoring.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.karnak.frontend.monitoring.component.MonitoringFilterBar.RangePreset;

/**
 * Date-range behaviour of the monitoring filter bar: presets keep hour precision, a
 * manual From/To edit switches to Custom with whole-day bounds.
 */
class MonitoringFilterBarTest {

	private final AtomicInteger changes = new AtomicInteger();

	private MonitoringFilterBar bar;

	private ComboBox<RangePreset> preset;

	private DatePicker from;

	private DatePicker to;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		bar = new MonitoringFilterBar(changes::incrementAndGet);
		preset = (ComboBox<RangePreset>) bar.getChildren().findFirst().orElseThrow();
		List<DatePicker> pickers = bar.getChildren()
			.filter(DatePicker.class::isInstance)
			.map(DatePicker.class::cast)
			.toList();
		from = pickers.get(0);
		to = pickers.get(1);
	}

	private static LocalDateTime now() {
		return LocalDateTime.now(ZoneId.of("CET"));
	}

	private static void assertAround(LocalDateTime expected, LocalDateTime actual) {
		assertTrue(Duration.between(expected, actual).abs().toSeconds() < 5, expected + " vs " + actual);
	}

	@Test
	void defaults_to_last_24_hours_without_firing() {
		TransferStatusFilter filter = bar.getFilter();
		assertEquals(RangePreset.LAST_24H, preset.getValue());
		assertAround(now().minusHours(24), filter.getStart());
		assertAround(now(), filter.getEnd());
		assertEquals(filter.getStart().toLocalDate(), from.getValue());
		assertEquals(filter.getEnd().toLocalDate(), to.getValue());
		assertEquals(0, changes.get());
	}

	@Test
	void preset_keeps_hour_precision_and_fires_once() {
		preset.setValue(RangePreset.LAST_HOUR);

		assertAround(now().minusHours(1), bar.getFilter().getStart());
		assertAround(now(), bar.getFilter().getEnd());
		assertEquals(RangePreset.LAST_HOUR, preset.getValue());
		assertEquals(1, changes.get());
	}

	@Test
	void preset_all_clears_the_range() {
		preset.setValue(RangePreset.ALL);

		assertNull(from.getValue());
		assertNull(to.getValue());
		assertNull(bar.getFilter().getStart());
		assertNull(bar.getFilter().getEnd());
		assertNull(to.getMin());
		assertNull(from.getMax());
	}

	@Test
	void manual_edit_switches_to_custom_whole_days() {
		LocalDate start = LocalDate.of(2026, 3, 2);
		LocalDate end = LocalDate.of(2026, 3, 9);
		from.setValue(start);
		to.setValue(end);

		assertEquals(RangePreset.CUSTOM, preset.getValue());
		assertEquals(start.atStartOfDay(), bar.getFilter().getStart());
		assertEquals(end.atTime(LocalTime.MAX), bar.getFilter().getEnd());
		assertEquals(2, changes.get());
		assertEquals(start, to.getMin());
		assertEquals(end, from.getMax());
	}

	@Test
	void half_range_is_open_ended() {
		to.clear();

		assertEquals(RangePreset.CUSTOM, preset.getValue());
		assertEquals(from.getValue().atStartOfDay(), bar.getFilter().getStart());
		assertNull(bar.getFilter().getEnd());
		assertNull(from.getMax());
	}

	@Test
	void reversed_range_keeps_previous_query() {
		LocalDateTime previousStart = bar.getFilter().getStart();
		LocalDateTime previousEnd = bar.getFilter().getEnd();

		from.setValue(to.getValue().plusDays(3));

		assertEquals(previousStart, bar.getFilter().getStart());
		assertEquals(previousEnd, bar.getFilter().getEnd());
		assertEquals(0, changes.get());
	}

	@Test
	void refresh_advances_preset_and_keeps_limits() {
		bar.refreshRange();

		assertAround(now(), bar.getFilter().getEnd());
		assertEquals(from.getValue(), to.getMin());
		assertEquals(to.getValue(), from.getMax());
		assertEquals(0, changes.get());
	}

	@Test
	void refresh_leaves_custom_range_untouched() {
		from.setValue(LocalDate.of(2026, 1, 1));
		to.setValue(LocalDate.of(2026, 1, 31));
		LocalDateTime end = bar.getFilter().getEnd();

		bar.refreshRange();

		assertEquals(LocalDate.of(2026, 1, 31).atTime(LocalTime.MAX), end);
		assertEquals(end, bar.getFilter().getEnd());
	}

	@Test
	void preset_after_custom_restores_valid_limits() {
		from.setValue(LocalDate.of(2020, 1, 1));
		to.setValue(LocalDate.of(2020, 1, 2));

		preset.setValue(RangePreset.LAST_7_DAYS);

		assertAround(now().minusDays(7), bar.getFilter().getStart());
		assertEquals(from.getValue(), to.getMin());
		assertEquals(to.getValue(), from.getMax());
		assertTrue(!from.isInvalid() && !to.isInvalid());
	}

}
