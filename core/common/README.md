# Core common

Owns the coroutine scope and dispatchers that every other module injects: `@ApplicationScope`, `@IoDispatcher`, and `@DefaultDispatcher`. It is the only module that creates a process-wide scope or names `Dispatchers.IO` or `Dispatchers.Default`. Services and jobs may still own a scope that they cancel when they are destroyed. It must not depend on Android or on any other project module.
