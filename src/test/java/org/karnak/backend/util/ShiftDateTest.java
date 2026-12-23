/*
 * Copyright (c) 2026 Karnak Team and other contributors.
 *
 * This program and the accompanying materials are made available under the terms of the Eclipse
 * Public License 2.0 which is available at https://www.eclipse.org/legal/epl-2.0, or the Apache
 * License, Version 2.0 which is available at https://www.apache.org/licenses/LICENSE-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0 OR Apache-2.0
 */
package org.karnak.backend.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.DateTimeException;
import java.util.List;
import java.util.TimeZone;
import org.dcm4che3.data.Attributes;
import org.dcm4che3.data.Tag;
import org.dcm4che3.data.VR;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.karnak.backend.data.entity.ArgumentEntity;

@DisplayNameGeneration(ReplaceUnderscores.class)
class ShiftDateTest {

	private static List<ArgumentEntity> shiftArgs(String days, String seconds) {
		return List.of(new ArgumentEntity("days", days), new ArgumentEntity("seconds", seconds));
	}

	@Test
	void date_by_days_shifts_backwards() {
		assertEquals("20200105", ShiftDate.dateByDays("20200110", 5));
	}

	@Test
	void time_by_seconds_shifts_backwards() {
		assertEquals("115900.000000", ShiftDate.timeBySeconds("120000", 60));
	}

	@Test
	void age_by_days_shifts_years() {
		assertEquals("031Y", ShiftDate.ageByDays("030Y", 365));
	}

	@Test
	void age_by_days_shifts_months() {
		assertEquals("011M", ShiftDate.ageByDays("010M", 30));
	}

	@Test
	void age_by_days_shifts_weeks() {
		assertEquals("006W", ShiftDate.ageByDays("005W", 7));
	}

	@Test
	void age_by_days_shifts_days_for_an_unknown_unit() {
		assertEquals("105D", ShiftDate.ageByDays("100D", 5));
	}

	@Test
	void shift_value_dispatches_on_the_date_vr() {
		Attributes dcm = new Attributes();
		dcm.setString(Tag.StudyDate, VR.DA, "20200110");

		assertEquals("20200105", ShiftDate.shiftValue(dcm, Tag.StudyDate, "20200110", 5, 0));
	}

	@Test
	void shift_value_returns_null_for_a_null_input() {
		Attributes dcm = new Attributes();

		assertNull(ShiftDate.shiftValue(dcm, Tag.StudyDate, null, 5, 0));
	}

	@Test
	void shift_value_returns_null_for_an_unsupported_vr() {
		Attributes dcm = new Attributes();
		dcm.setString(Tag.PatientName, VR.PN, "Doe^John");

		assertNull(ShiftDate.shiftValue(dcm, Tag.PatientName, "Doe^John", 5, 0));
	}

	@Test
	void shift_value_handles_a_datetime_tag() {
		Attributes dcm = new Attributes();
		dcm.setString(Tag.AcquisitionDateTime, VR.DT, "20200615120000");

		assertNotNull(ShiftDate.shiftValue(dcm, Tag.AcquisitionDateTime, "20200615120000", 5, 30));
	}

	@Test
	void shift_reads_the_day_and_second_arguments() {
		Attributes dcm = new Attributes();
		dcm.setString(Tag.StudyDate, VR.DA, "20200110");

		assertEquals("20200105", ShiftDate.shift(dcm, Tag.StudyDate, shiftArgs("5", "0")));
	}

	@Test
	void verify_shift_arguments_rejects_a_missing_argument() {
		List<ArgumentEntity> args = List.of(new ArgumentEntity("days", "5"));

		assertThrows(IllegalArgumentException.class, () -> ShiftDate.verifyShiftArguments(args));
	}

	private static Attributes single(int tag, VR vr, String value) {
		Attributes dcm = new Attributes();
		dcm.setString(tag, vr, value);
		return dcm;
	}

	private static String zeroTime(int tag, VR vr, String value, int days) {
		return ShiftDate.shiftValueZeroTime(single(tag, vr, value), tag, days);
	}

	@ParameterizedTest
	@CsvSource({ "20200310123456.123456, 20200307000000", "20200310235959, 20200307000000",
			"20200310000000, 20200307000000", "202003101234, 20200307000000", "2020031012, 20200307000000",
			"20200310, 20200307000000", "20200310123456+0100, 20200307000000", "20200310123456.5-0500, 20200307000000",
			"20200310-0500, 20200307000000" })
	void zero_time_keeps_only_the_shifted_date_of_a_date_time(String value, String expected) {
		assertEquals(expected, zeroTime(Tag.AcquisitionDateTime, VR.DT, value, 3));
	}

	@ParameterizedTest
	@CsvSource({ "20200301, 1, 20200229", "20210301, 1, 20210228", "20200101, 1, 20191231", "20191231, -1, 20200101",
			"20200110, 0, 20200110" })
	void zero_time_gives_a_date_time_the_same_date_as_a_date(String date, int days, String expected) {
		assertEquals(expected, zeroTime(Tag.StudyDate, VR.DA, date, days));
		assertEquals(expected + "000000", zeroTime(Tag.AcquisitionDateTime, VR.DT, date + "000500", days));
	}

	@ParameterizedTest
	@ValueSource(strings = { "UTC", "Pacific/Kiritimati", "Etc/GMT+12" })
	void zero_time_takes_the_date_as_written_in_any_time_zone(String zone) {
		TimeZone initial = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone(zone));

			assertEquals("20191231000000", zeroTime(Tag.AcquisitionDateTime, VR.DT, "20200101003000+1400", 1));
			assertEquals("20191231000000", zeroTime(Tag.AcquisitionDateTime, VR.DT, "20200101233000-1200", 1));
		}
		finally {
			TimeZone.setDefault(initial);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "120000", "235959.999999", "0930", "07", "000000" })
	void zero_time_sets_a_time_to_midnight(String value) {
		assertEquals("000000", zeroTime(Tag.StudyTime, VR.TM, value, 3));
	}

	@Test
	void zero_time_shifts_an_age_like_shift_does() {
		assertEquals("031Y", zeroTime(Tag.PatientAge, VR.AS, "030Y", 365));
	}

	@ParameterizedTest
	@ValueSource(strings = { "2020", "202003", "2020031", "2020-0500", "202003+0100", "2020.03.10", "20201341120000",
			"20200232", "unknown" })
	void zero_time_rejects_a_date_time_without_a_complete_valid_date(String value) {
		Attributes dcm = single(Tag.AcquisitionDateTime, VR.DT, value);

		assertThrows(DateTimeException.class, () -> ShiftDate.shiftValueZeroTime(dcm, Tag.AcquisitionDateTime, 3));
	}

	@Test
	void zero_time_returns_null_without_a_value_or_for_another_vr() {
		assertNull(ShiftDate.shiftValueZeroTime(new Attributes(), Tag.StudyDate, 3));
		assertNull(ShiftDate.shiftValueZeroTime(single(Tag.PatientName, VR.PN, "Doe^John"), Tag.PatientName, 3));
	}

	@Test
	void shift_zero_time_only_needs_the_days_argument() {
		Attributes dcm = single(Tag.AcquisitionDateTime, VR.DT, "20200110000010");

		assertEquals("20200105000000",
				ShiftDate.shiftZeroTime(dcm, Tag.AcquisitionDateTime, List.of(new ArgumentEntity("days", "5"))));
		// seconds, accepted so that a shift element only needs its option renamed, has no
		// effect: it must not move the date back a day
		assertEquals("20200105000000", ShiftDate.shiftZeroTime(dcm, Tag.AcquisitionDateTime, shiftArgs("5", "3600")));
	}

	@ParameterizedTest
	@ValueSource(strings = { "", " ", "five", "1.5", "12345678901" })
	void verify_zero_time_arguments_rejects_days_that_are_not_an_integer(String days) {
		List<ArgumentEntity> args = List.of(new ArgumentEntity("days", days));

		assertThrows(IllegalArgumentException.class, () -> ShiftDate.verifyZeroTimeArguments(args));
	}

	@Test
	void verify_zero_time_arguments_rejects_missing_days() {
		List<ArgumentEntity> args = List.of(new ArgumentEntity("seconds", "5"));

		assertThrows(IllegalArgumentException.class, () -> ShiftDate.verifyZeroTimeArguments(args));
	}

}
