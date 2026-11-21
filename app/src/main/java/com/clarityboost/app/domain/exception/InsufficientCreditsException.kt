package com.clarityboost.app.domain.exception

class InsufficientCreditsException(message: String = "Not enough credits to perform this action.") : Exception(message)
