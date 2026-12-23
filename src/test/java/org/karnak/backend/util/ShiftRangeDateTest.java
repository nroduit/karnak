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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.dcm4che3.data.Attributes;
import org.dcm4che3.data.Tag;
import org.dcm4che3.data.VR;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Test;
import org.karnak.backend.data.entity.ArgumentEntity;
import org.karnak.backend.model.profilepipe.HMAC;
import org.karnak.backend.model.profilepipe.HashContext;

/**
 * {@link ShiftRangeDate} derives a deterministic shift inside a configured range from the
 * patient id via the {@link HMAC}; the same patient always yields the same shifted date.
 */
@DisplayNameGeneration(ReplaceUnderscores.class)
class ShiftRangeDateTest {

	private static HMAC hmac() {
		return new HMAC(new HashContext(HMAC.hexToByte("0123456789abcdef0123456789abcdef"), "PATIENT-1"));
	}

	private static List<ArgumentEntity> rangeArgs() {
		return List.of(new ArgumentEntity("max_days", "30"), new ArgumentEntity("max_seconds", "3600"));
	}

	@Test
	void shifts_a_date_deterministically_within_the_range() {
		Attributes dcm = new Attributes();
		dcm.setString(Tag.StudyDate, VR.DA, "20200615");

		String first = ShiftRangeDate.shift(dcm, Tag.StudyDate, rangeArgs(), hmac());
		String second = ShiftRangeDate.shift(dcm, Tag.StudyDate, rangeArgs(), hmac());

		assertEquals(first, second);
		assertTrue(first.matches("\\d{8}"), first);
	}

	@Test
	void verify_shift_arguments_rejects_a_missing_max_argument() {
		List<ArgumentEntity> args = List.of(new ArgumentEntity("max_days", "30"));

		assertThrows(IllegalArgumentException.class, () -> ShiftRangeDate.verifyShiftArguments(args));
	}

	private static HMAC hmacFor(String patientId) {
		return new HMAC(new HashContext(HMAC.hexToByte("0123456789abcdef0123456789abcdef"), patientId));
	}

	@Test
	void zero_time_draws_the_same_day_shift_as_shift_range() {
		List<ArgumentEntity> args = List.of(new ArgumentEntity("min_days", "30"), new ArgumentEntity("max_days", "365"),
				new ArgumentEntity("max_seconds", "0"));
		Attributes dcm = new Attributes();
		dcm.setString(Tag.StudyDate, VR.DA, "20200615");
		dcm.setString(Tag.StudyTime, VR.TM, "134500");
		dcm.setString(Tag.AcquisitionDateTime, VR.DT, "20200615134500.25");
		Set<String> dates = new HashSet<>();

		for (int patient = 0; patient < 50; patient++) {
			HMAC hmac = hmacFor("PATIENT-" + patient);
			String date = ShiftRangeDate.shift(dcm, Tag.StudyDate, args, hmac);
			dates.add(date);

			assertEquals(date, ShiftRangeDate.shiftZeroTime(dcm, Tag.StudyDate, args, hmac));
			assertEquals(date + "000000", ShiftRangeDate.shiftZeroTime(dcm, Tag.AcquisitionDateTime, args, hmac));
			assertEquals("000000", ShiftRangeDate.shiftZeroTime(dcm, Tag.StudyTime, args, hmac));
		}

		assertTrue(dates.size() > 1, "the shift depends on the patient");
	}

	@Test
	void zero_time_only_needs_max_days() {
		Attributes dcm = new Attributes();
		dcm.setString(Tag.AcquisitionDateTime, VR.DT, "20200615134500");

		String shifted = ShiftRangeDate.shiftZeroTime(dcm, Tag.AcquisitionDateTime,
				List.of(new ArgumentEntity("max_days", "30")), hmac());

		assertTrue(shifted.matches("2020(05|06)\\d{2}000000"), shifted);
	}

	@Test
	void verify_zero_time_arguments_rejects_missing_or_non_integer_bounds() {
		List<ArgumentEntity> noMax = List.of(new ArgumentEntity("min_days", "1"));
		List<ArgumentEntity> badMax = List.of(new ArgumentEntity("max_days", "a year"));
		List<ArgumentEntity> badMin = List.of(new ArgumentEntity("max_days", "30"), new ArgumentEntity("min_days", ""));

		assertThrows(IllegalArgumentException.class, () -> ShiftRangeDate.verifyZeroTimeArguments(noMax));
		assertThrows(IllegalArgumentException.class, () -> ShiftRangeDate.verifyZeroTimeArguments(badMax));
		assertThrows(IllegalArgumentException.class, () -> ShiftRangeDate.verifyZeroTimeArguments(badMin));
	}

}
