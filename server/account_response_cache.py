"""HTTP cache policy for routes that resolve a reader's identity."""

from functools import wraps

from django.utils.cache import patch_vary_headers


def private_account_response(view):
    """Keep every variant, including guest and error responses, out of HTTP caches."""
    @wraps(view)
    def wrapped(request, *args, **kwargs):
        response = view(request, *args, **kwargs)
        response["Cache-Control"] = "private, no-store"
        patch_vary_headers(response, ("Authorization",))
        return response

    return wrapped
