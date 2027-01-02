package com.damir.budget.ui.components

import com.damir.budget.data.OpKind

fun opKindTitle(kind: OpKind): String = when (kind) {
    OpKind.INCOME -> "Доход"
    OpKind.EXPENSE -> "Расход"
    OpKind.RESERVE_IN -> "Отложено в фонд или резерв"
    OpKind.RESERVE_OUT -> "Возврат из фонда или резерва"
    OpKind.FUND_PAYOUT -> "Выплата из фонда"
    OpKind.CREDIT_PAYMENT -> "Платёж по кредиту"
    OpKind.PERSON_DEBT_PAYMENT -> "Платёж по долгу человеку"
    OpKind.PERSON_DEBT_COLLECTION -> "Возврат долга вам"
    OpKind.LOAN_RECEIVED -> "Получено в долг"
    OpKind.LOAN_ISSUED -> "Выдано в долг"
    OpKind.ADJUSTMENT -> "Корректировка свободного остатка"
    OpKind.SAVINGS_IN -> "Отложено в копилку"
    OpKind.SAVINGS_OUT -> "Возврат из копилки"
    OpKind.SAVINGS_PAYOUT -> "Трата из копилки"
}
