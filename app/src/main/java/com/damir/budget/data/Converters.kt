package com.damir.budget.data

import androidx.room.TypeConverter
import com.damir.budget.domain.DebtDirection
import com.damir.budget.domain.PersonDebtMode
import com.damir.budget.domain.Recurrence
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun dateToEpochDay(date: LocalDate?): Long? = date?.toEpochDay()

    @TypeConverter
    fun epochDayToDate(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun categoryTypeToString(value: CategoryType): String = value.name

    @TypeConverter
    fun stringToCategoryType(value: String): CategoryType = CategoryType.valueOf(value)

    @TypeConverter
    fun opKindToString(value: OpKind): String = value.name

    @TypeConverter
    fun stringToOpKind(value: String): OpKind = OpKind.valueOf(value)

    @TypeConverter
    fun recurrenceToString(value: Recurrence): String = value.name

    @TypeConverter
    fun stringToRecurrence(value: String): Recurrence = Recurrence.valueOf(value)

    @TypeConverter
    fun directionToString(value: DebtDirection): String = value.name

    @TypeConverter
    fun stringToDirection(value: String): DebtDirection = DebtDirection.valueOf(value)

    @TypeConverter
    fun modeToString(value: PersonDebtMode): String = value.name

    @TypeConverter
    fun stringToMode(value: String): PersonDebtMode = PersonDebtMode.valueOf(value)
}
