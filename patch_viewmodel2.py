import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt', 'r') as f:
    content = f.read()

target = "val errorMessage = _errorMessage.asStateFlow()"
new_val = """val errorMessage = _errorMessage.asStateFlow()

    val tierLabel: StateFlow<String> = flow {
        emit(deviceCapabilityManager.getTierLabel())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "Standard"
    )"""

content = content.replace(target, new_val)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt', 'w') as f:
    f.write(content)
