package com.ubaydullayev.expensetracker.data.local.mapper

import com.ubaydullayev.expensetracker.data.local.entity.BudgetEntity
import com.ubaydullayev.expensetracker.data.local.entity.ContributionEntity
import com.ubaydullayev.expensetracker.data.local.entity.NotificationEntity
import com.ubaydullayev.expensetracker.data.local.entity.RecurringBillEntity
import com.ubaydullayev.expensetracker.data.local.entity.SavingGoalEntity
import com.ubaydullayev.expensetracker.data.local.entity.TransactionEntity
import com.ubaydullayev.expensetracker.domain.model.Budget
import com.ubaydullayev.expensetracker.domain.model.Contribution
import com.ubaydullayev.expensetracker.domain.model.GoalStatus
import com.ubaydullayev.expensetracker.domain.model.Notification
import com.ubaydullayev.expensetracker.domain.model.NotificationType
import com.ubaydullayev.expensetracker.domain.model.RecurringBill
import com.ubaydullayev.expensetracker.domain.model.RecurringFrequency
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.domain.model.Transaction

fun TransactionEntity.toDomainModel(): Transaction {

    return Transaction(
        id = id,
        title = title,
        category = category,
        amount = amount,
        isIncome = isIncome,
        timestamp = timestamp,
        isRecurring = isRecurring,
        hasAttachment = hasAttachment,
        note = note
    )
}

// Domain -> Entity (bazaga yozganda ishlatiladi)
fun Transaction.toEntity(): TransactionEntity {
    return TransactionEntity(
        id = id,
        title = title,
        category = category,
        amount = amount,
        isIncome = isIncome,
        timestamp = timestamp,
        isRecurring = isRecurring,
        hasAttachment = hasAttachment,
        note = note
    )
}



fun SavingGoalEntity.toDomainModel(): SavingGoal {
    return SavingGoal(
        id = id,
        title = title,
        category = category,
        estimatedDate = estimatedDate,
        priority = priority,
        targetDate = targetDate,
        currentAmount = currentAmount,
        targetAmount = targetAmount,
        status = try {
            GoalStatus.valueOf(status)
        } catch (e: IllegalArgumentException) {
            GoalStatus.ACTIVE
        }
    )
}

fun SavingGoal.toEntity(): SavingGoalEntity {
    return SavingGoalEntity(
        id = id,
        title = title,
        category = category,
        estimatedDate = estimatedDate,
        priority = priority,
        targetDate = targetDate,
        currentAmount = currentAmount,
        targetAmount = targetAmount,
        status = status.name
    )
}

fun BudgetEntity.toDomainModel(): Budget {
    return Budget(
        id = id,
        title = title,
        category = category,
        spentAmount = spentAmount,
        limitAmount = limitAmount
    )
}

fun Budget.toEntity(): BudgetEntity {
    return BudgetEntity(
        id = id,
        title = title,
        category = category,
        spentAmount = spentAmount,
        limitAmount = limitAmount
    )
}

fun ContributionEntity.toDomainModel(): Contribution {
    return Contribution(
        id = id,
        goalId = goalId,
        amount = amount,
        timestamp = timestamp
    )
}

fun Contribution.toEntity(): ContributionEntity {
    return ContributionEntity(
        id = id,
        goalId = goalId,
        amount = amount,
        timestamp = timestamp
    )
}

fun NotificationEntity.toDomainModel() = Notification(
    id = id,
    title = title,
    message = message,
    type = try {
        NotificationType.valueOf(type)
    } catch (e: IllegalArgumentException) {
        NotificationType.BUDGET
    },
    timestamp = timestamp,
    isRead = isRead
)

fun Notification.toEntity() = NotificationEntity(
    id = id,
    title = title,
    message = message,
    type = type.name,
    timestamp = timestamp,
    isRead = isRead
)
fun RecurringBillEntity.toDomainModel() = RecurringBill(
    id = id,
    title = title,
    category = category,
    amount = amount,
    frequency = RecurringFrequency.from(frequency),
    nextDue = nextDue,
    anchorDay = anchorDay,
    isPaused = isPaused,
    createdAt = createdAt
)

fun RecurringBill.toEntity() = RecurringBillEntity(
    id = id,
    title = title,
    category = category,
    amount = amount,
    frequency = frequency.name,
    nextDue = nextDue,
    anchorDay = anchorDay,
    isPaused = isPaused,
    createdAt = createdAt
)
