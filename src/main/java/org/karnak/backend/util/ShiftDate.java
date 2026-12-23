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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.dcm4che3.data.Attributes;
import org.dcm4che3.img.util.DateTimeUtils;
import org.jspecify.annotations.NullUnmarked;
import org.jspecify.annotations.Nullable;
import org.karnak.backend.data.entity.ArgumentEntity;

@Slf4j
@NullUnmarked
public class ShiftDate {

	/** Time of day written by the options that discard the time. */
	private static final String MIDNIGHT = "000000";

	/** The full date every date-time must start with to be shifted. */
	private static final Pattern DATE_OF_DATETIME = Pattern.compile("^\\d{8}");

	private ShiftDate() {
	}

	public static String dateByDays(String date, int shiftDays) {
		LocalDate localDate = DateTimeUtils.parseDA(date);
		LocalDate dummyLocalDate = localDate.minusDays(shiftDays);
		return DateTimeUtils.formatDA(dummyLocalDate);
	}

	public static String timeBySeconds(String time, int shiftSeconds) {
		LocalTime localTime = DateTimeUtils.parseTM(time);
		LocalTime dummyLocalTime = localTime.minusSeconds(shiftSeconds);
		return DateTimeUtils.formatTM(dummyLocalTime);
	}

	public static String datetimeByDays(Date dateTime, int shiftDays, int shiftSeconds) {
		LocalDateTime localDateTime = LocalDateTime.ofInstant(dateTime.toInstant(), ZoneId.systemDefault());
		LocalDateTime dummyLocalDateTime = localDateTime.minusDays(shiftDays);
		dummyLocalDateTime = dummyLocalDateTime.minusSeconds(shiftSeconds);
		return DateTimeUtils.formatDT(dummyLocalDateTime);
	}

	private static String addMissingZero(String age, int targetLength) {
		return "0".repeat(Math.max(0, targetLength - age.length())) + age;
	}

	public static String ageByDays(String age, int shiftDays) {
		int intAge = Integer.parseInt(age.substring(0, 3));
		String formatAge = age.substring(3);

		int intDummyAge = switch (formatAge) {
			case "Y" -> intAge + shiftDays / 365;
			case "M" -> intAge + shiftDays / 30;
			case "W" -> intAge + shiftDays / 7;
			default -> intAge + shiftDays;
		};

		return addMissingZero(String.valueOf(intDummyAge), 3) + formatAge;
	}

	public static String shift(Attributes dcm, int tag, List<ArgumentEntity> argumentEntities)
			throws DateTimeException {
		verifyShiftArguments(argumentEntities);

		String dcmElValue = dcm.getString(tag);
		int shiftDays = ArgumentUtil.intValue(argumentEntities, "days", -1);
		int shiftSeconds = ArgumentUtil.intValue(argumentEntities, "seconds", -1);
		return shiftValue(dcm, tag, dcmElValue, shiftDays, shiftSeconds);
	}

	public static String shiftValue(Attributes dcm, int tag, String dcmElValue, int shiftDays, int shiftSeconds) {
		if (dcmElValue != null) {
			return switch (dcm.getVR(tag)) {
				case AS -> ShiftDate.ageByDays(dcmElValue, shiftDays);
				case DA -> ShiftDate.dateByDays(dcmElValue, shiftDays);
				case DT -> ShiftDate.datetimeByDays(dcm.getDate(tag), shiftDays, shiftSeconds);
				case TM -> ShiftDate.timeBySeconds(dcmElValue, shiftSeconds);
				default -> null;
			};
		}
		else {
			return null;
		}
	}

	/**
	 * {@code shift_zero_time} option: shifts dates as {@code shift} does and sets every
	 * time of day to midnight, see {@link #shiftValueZeroTime}.
	 */
	public static @Nullable String shiftZeroTime(Attributes dcm, int tag, List<ArgumentEntity> argumentEntities)
			throws DateTimeException {
		verifyZeroTimeArguments(argumentEntities);

		return shiftValueZeroTime(dcm, tag, ArgumentUtil.intValue(argumentEntities, "days", 0));
	}

	/**
	 * Shifts the date part of the value of {@code tag} and discards its time of day: a DA
	 * or AS value is shifted by the number of days, a TM value becomes midnight and a DT
	 * value becomes its shifted date at midnight.
	 *
	 * <p>
	 * The date of a DT value is taken as written, without time zone conversion, and its
	 * UTC offset is dropped. It therefore always matches the DA value of the same day.
	 * @param dcm dataset being de-identified
	 * @param tag tag whose value must be shifted
	 * @param shiftDays number of days to subtract
	 * @return the new value, or {@code null} when there is no value or the VR is not a
	 * date, time or age
	 * @throws DateTimeException if a DA or DT value does not hold a complete, valid date
	 */
	public static @Nullable String shiftValueZeroTime(Attributes dcm, int tag, int shiftDays) throws DateTimeException {
		String value = dcm.getString(tag);
		if (value == null) {
			return null;
		}
		return switch (dcm.getVR(tag)) {
			case AS -> ageByDays(value, shiftDays);
			case DA -> dateByDays(value, shiftDays);
			case DT -> dateByDays(dateOfDateTime(value), shiftDays) + MIDNIGHT;
			case TM -> MIDNIGHT;
			default -> null;
		};
	}

	private static String dateOfDateTime(String dateTime) {
		Matcher matcher = DATE_OF_DATETIME.matcher(dateTime);
		if (!matcher.find()) {
			// A year or a month alone cannot be shifted by days
			throw new DateTimeException("Date time without a complete date: " + dateTime);
		}
		return matcher.group();
	}

	public static void verifyZeroTimeArguments(List<ArgumentEntity> argumentEntities) throws IllegalArgumentException {
		String days = ArgumentUtil.stringValue(argumentEntities, "days", null);
		if (days == null || !days.matches("-?\\d{1,9}")) {
			throw new IllegalArgumentException(
					"Cannot build the option shift_zero_time: the days argument must be an integer, given " + days);
		}
	}

	public static void verifyShiftArguments(List<ArgumentEntity> argumentEntities) throws IllegalArgumentException {
		if (argumentEntities.stream().noneMatch(argument -> argument.getArgumentKey().equals("seconds"))
				|| argumentEntities.stream().noneMatch(argument -> argument.getArgumentKey().equals("days"))) {
			List<String> args = argumentEntities.stream().map(ArgumentEntity::getArgumentKey).toList();
			IllegalArgumentException missingParameters = new IllegalArgumentException(
					"Cannot build the option ShiftDate: Missing argument, the class need [seconds, days] as parameters. Parameters given "
							+ args);
			log.error("Missing argument, the class need seconds and days as parameters", missingParameters);
			throw missingParameters;
		}
	}

}
