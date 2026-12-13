"""Keep legacy URL submission available only to explicitly opted-in local servers."""

from functools import wraps

from django.conf import settings
from django.http import JsonResponse


def local_url_analysis_enabled():
    return settings.ENABLE_LOCAL_URL_ANALYSIS and not (settings.IS_PRODUCTION or settings.IS_VERCEL_DEPLOYMENT)


def require_local_url_analysis(view):
    @wraps(view)
    def guarded(request, *args, **kwargs):
        if not local_url_analysis_enabled():
            return JsonResponse(
                {"error": {"code": "ANALYSIS_DISABLED", "message": "링크 분석을 제공하지 않아요."}},
                status=404,
                headers={"Cache-Control": "no-store"},
            )
        return view(request, *args, **kwargs)

    return guarded
