package com.helstop.core.data.ongoing

/** The phone has no space left to save an **Ongoing Journey**. */
class PhoneFullException(cause: Throwable) : Exception("The phone is full.", cause)
