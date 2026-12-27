from fastapi import FastAPI
from api.adversarial import router as adversarial_router
from api.analyze import router as analyze_router
from api.scope_drift import router as scope_drift_router
app = FastAPI(
    title="BriefReady AI Service",
    version="1.0.0"
)
app.include_router(analyze_router)
app.include_router(scope_drift_router)
app.include_router(adversarial_router)
