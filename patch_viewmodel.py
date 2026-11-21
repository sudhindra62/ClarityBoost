import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt', 'r') as f:
    content = f.read()

old_constructor = """    @ApplicationContext private val context: Context
) : ViewModel() {"""
new_constructor = """    @ApplicationContext private val context: Context,
    private val deviceCapabilityManager: com.clarityboost.app.data.enhancement.DeviceCapabilityManager
) : ViewModel() {"""
content = content.replace(old_constructor, new_constructor)

old_stateflow = """    val isPremium: StateFlow<Boolean> = gatekeeper.isPremium()
        .stateIn(viewModelScope, SharingStarted.Lazily, false)"""
new_stateflow = """    val isPremium: StateFlow<Boolean> = gatekeeper.isPremium()
        .stateIn(viewModelScope, SharingStarted.Lazily, false)
        
    val tierLabel: StateFlow<String> = flow {
        emit(deviceCapabilityManager.getTierLabel())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "Standard"
    )"""
content = content.replace(old_stateflow, new_stateflow)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt', 'w') as f:
    f.write(content)

