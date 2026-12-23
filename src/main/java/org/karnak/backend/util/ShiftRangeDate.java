/*
 * Copyright (c) 2020-2026 Karnak Team and other contributors.
 *
 * This program and the accompanying materials are made available under the terms of the Eclipse
 * Public License 2.0 which is available at https://www.eclipse.org/legal/epl-2.0, or the Apache
 * License, Version 2.0 which is available at https://www.apache.org/licenses/LICENSE-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0 OR Apache-2.0
 */
package org.karnak.backend.util;

import java.time.DateTimeException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.dcm4che3.data.Attributes;
import org.jspecify.annotations.Nullable;
import org.karnak.backend.data.entity.ArgumentEntity;
import org.karnak.backend.model.profilepipe.HMAC;

@Slf4j
public class ShiftRangeDate {

	private ShiftRangeDate() {
	}

	public static void verifyShiftArguments(List<ArgumentEntity> argumentEntities) throws IllegalArgumentException {
		if (argumentEntities.stream().noneMatch(argument -> argument.getArgumentKey().equals("max_seconds"))
				|| argumentEntities.stream().noneMatch(argument -> argument.getArgumentKey().equals("max_days"))) {
			List<String> args = argumentEntities.stream().map(ArgumentEntity::getArgumentKey).toList();
			String text = "Cannot build the option ShiftRangeDate: Missing argument, the class minimum need [max_seconds, max_days] as parameters. Parameters given "
					+ args;

			IllegalArgumentException missingParameters = new IllegalArgumentException(text);
			log.error(text, missingParameters);
			throw missingParameters;
		}
	}

	public static String shift(Attributes dcm, int tag, List<ArgumentEntity> argumentEntities, HMAC hmac)
			throws DateTimeException {
		verifyShiftArguments(argumentEntities);

		int shiftMaxSeconds = ArgumentUtil.intValue(argumentEntities, "max_seconds", -1);
		int shiftMaxDays = ArgumentUtil.intValue(argumentEntities, "max_days", -1);
		int shiftMinSeconds = ArgumentUtil.intValue(argumentEntities, "min_seconds", 0);
		int shiftMinDays = ArgumentUtil.intValue(argumentEntities, "min_days", 0);

		String dcmElValue = dcm.getString(tag);
		String patientID = hmac.getHashContext().patientID();
		int shiftDays = (int) hmac.scaleHash(patientID, shiftMinDays, shiftMaxDays);
		int shiftSeconds = (int) hmac.scaleHash(patientID, shiftMinSeconds, shiftMaxSeconds);

		return ShiftDate.shiftValue(dcm, tag, dcmElValue, shiftDays, shiftSeconds);
	}

	/**
	 * {@code shift_range_zero_time} option: draws the same number of days for a patient
	 * as {@code shift_range} with the same bounds, and sets every time of day to
	 * midnight, see {@link ShiftDate#shiftValueZeroTime}.
	 */
	public static @Nullable String shiftZeroTime(Attributes dcm, int tag, List<ArgumentEntity> argumentEntities,
			HMAC hmac) throws DateTimeException {
		verifyZeroTimeArguments(argumentEntities);

		int shiftMinDays = ArgumentUtil.intValue(argumentEntities, "min_days", 0);
		int shiftMaxDays = ArgumentUtil.intValue(argumentEntities, "max_days", 0);
		String patientID = hmac.getHashContext().patientID();
		int shiftDays = (int) hmac.scaleHash(patientID, shiftMinDays, shiftMaxDays);

		return ShiftDate.shiftValueZeroTime(dcm, tag, shiftDays);
	}

	public static void verifyZeroTimeArguments(List<ArgumentEntity> argumentEntities) throws IllegalArgumentException {
		String maxDays = ArgumentUtil.stringValue(argumentEntities, "max_days", null);
		String minDays = ArgumentUtil.stringValue(argumentEntities, "min_days", "0");
		if (maxDays == null || !maxDays.matches("-?\\d{1,9}") || !minDays.matches("-?\\d{1,9}")) {
			throw new IllegalArgumentException(
					"Cannot build the option shift_range_zero_time: max_days, and min_days when given, must be integers, given max_days="
							+ maxDays + " min_days=" + minDays);
		}
	}

}
