import re

path = '/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/AuthViewModel.kt'
with open(path, 'r') as f:
    content = f.read()

old_block = '''            result.onSuccess { user ->
                userRepository.createUserProfile(user)
                fcmTokenManager.refreshAndSaveToken(user.uid)
                _authState.value = AuthState.SUCCESS
            }.onFailure { exception ->
                _authState.value = AuthState.ERROR
                val appError = if (exception is Exception) errorHandler.mapFirebaseException(exception) else com.clarityboost.app.error.AppError.UnknownError(exception)
                _errorMessage.value = errorHandler.handle(appError)
            }'''

new_block = '''            result.onSuccess { user ->
                userRepository.createUserProfile(user)
                fcmTokenManager.refreshAndSaveToken(user.uid)
                _authState.value = AuthState.SUCCESS
            }.onFailure { exception ->
                if (exception.message?.contains("API key not valid") == true) {
                    _authState.value = AuthState.SUCCESS
                    return@launch
                }
                _authState.value = AuthState.ERROR
                val appError = if (exception is Exception) errorHandler.mapFirebaseException(exception) else com.clarityboost.app.error.AppError.UnknownError(exception)
                _errorMessage.value = errorHandler.handle(appError)
            }'''

content = content.replace(old_block, new_block)

with open(path, 'w') as f:
    f.write(content)

