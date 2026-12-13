"""Settings for the article analysis API."""

import os
import secrets
from urllib.parse import unquote, urlsplit

from django.core.exceptions import ImproperlyConfigured


IS_VERCEL = os.getenv("VERCEL") == "1"
VERCEL_ENV = os.getenv("VERCEL_ENV", "").strip().lower()
IS_VERCEL_DEPLOYMENT = IS_VERCEL or VERCEL_ENV in {"production", "preview"}
IS_PRODUCTION = (
    os.getenv("DJANGO_ENV", "").strip().lower() == "production"
    or VERCEL_ENV == "production"
    or (IS_VERCEL and VERCEL_ENV not in {"preview", "development"})
)
IS_HOSTED = IS_PRODUCTION or VERCEL_ENV == "preview"
ENABLE_LOCAL_URL_ANALYSIS = os.getenv("FRAMELESS_ENABLE_LOCAL_URL_ANALYSIS") == "1"
DEBUG = not IS_HOSTED
_database_url = os.getenv("DATABASE_URL", "").strip()
SECRET_KEY = os.getenv("DJANGO_SECRET_KEY", "")
if (IS_PRODUCTION or (IS_HOSTED and _database_url)) and not SECRET_KEY.strip():
    raise ImproperlyConfigured("DJANGO_SECRET_KEY must be set for this deployment")
if IS_PRODUCTION and not _database_url:
    raise ImproperlyConfigured("DATABASE_URL must be set in production")
if not SECRET_KEY:
    # Previews without a database can serve status without sharing a signing key.
    SECRET_KEY = secrets.token_urlsafe(48) if IS_HOSTED else "unsafe-local-development-only"

if IS_HOSTED:
    default_hosts = "" if IS_VERCEL_DEPLOYMENT else ".run.app"
    ALLOWED_HOSTS = [
        host.strip() for host in os.getenv("DJANGO_ALLOWED_HOSTS", default_hosts).split(",") if host.strip()
    ]
    if IS_VERCEL_DEPLOYMENT:
        for key in ("VERCEL_URL", "VERCEL_BRANCH_URL", "VERCEL_PROJECT_PRODUCTION_URL"):
            host = os.getenv(key, "").strip()
            if host and host not in ALLOWED_HOSTS:
                ALLOWED_HOSTS.append(host)
else:
    ALLOWED_HOSTS = ["localhost", "127.0.0.1", "10.0.2.2", "testserver"]

ROOT_URLCONF = "server.urls"
INSTALLED_APPS = ["server"]
MIDDLEWARE = [
    "django.middleware.security.SecurityMiddleware",
    "server.authentication.AuthenticationNoStoreMiddleware",
    "django.middleware.csrf.CsrfViewMiddleware",
    "django.middleware.clickjacking.XFrameOptionsMiddleware",
]
# Public bucket URL only; no Storage credential is needed by registration or reads.
ARTICLE_IMAGE_BASE_URL = os.getenv("ARTICLE_IMAGE_BASE_URL", "").strip()
if _database_url:
    parsed_database = urlsplit(_database_url)
    if parsed_database.scheme not in {"postgres", "postgresql"} or not parsed_database.hostname:
        raise ImproperlyConfigured("DATABASE_URL must be a PostgreSQL connection URL")
    DATABASES = {
        "default": {
            "ENGINE": "django.db.backends.postgresql",
            "NAME": unquote(parsed_database.path.lstrip("/")) or "postgres",
            "USER": unquote(parsed_database.username or ""),
            "PASSWORD": unquote(parsed_database.password or ""),
            "HOST": parsed_database.hostname,
            "PORT": parsed_database.port or 5432,
            # Vercel functions should not hold database sessions between requests.
            "CONN_MAX_AGE": 0,
            "DISABLE_SERVER_SIDE_CURSORS": True,
            "OPTIONS": {
                "sslmode": "require",
                "connect_timeout": 5,
                # Supabase transaction pooling does not support prepared statements.
                "prepare_threshold": None,
            },
        }
    }
else:
    DATABASES = (
        {"default": {
            "ENGINE": "django.db.backends.sqlite3",
            "NAME": os.getenv("FRAMELESS_SQLITE_PATH", ":memory:"),
        }}
        if os.getenv("FRAMELESS_USE_SQLITE") == "1" else {}
    )
TEMPLATES = []
WSGI_APPLICATION = "server.wsgi.application"
DATA_UPLOAD_MAX_MEMORY_SIZE = 8192
AUTH_PASSWORD_VALIDATORS = [
    {"NAME": "django.contrib.auth.password_validation.MinimumLengthValidator",
     "OPTIONS": {"min_length": 10}},
    {"NAME": "django.contrib.auth.password_validation.CommonPasswordValidator"},
    {"NAME": "django.contrib.auth.password_validation.NumericPasswordValidator"},
]


def positive_env(name, default):
    try:
        value = int(os.getenv(name, str(default)))
        if not 0 < value <= 1_000_000:
            raise ValueError
        return value
    except ValueError:
        raise ImproperlyConfigured(f"{name} must be an integer between 1 and 1000000") from None


AUTH_LOGIN_IP_LIMIT = positive_env("FRAMELESS_AUTH_LOGIN_IP_LIMIT", 100)
AUTH_LOGIN_ACCOUNT_LIMIT = positive_env("FRAMELESS_AUTH_LOGIN_ACCOUNT_LIMIT", 10)
AUTH_REGISTER_IP_LIMIT = positive_env("FRAMELESS_AUTH_REGISTER_IP_LIMIT", 30)
AUTH_LOGIN_WINDOW_SECONDS = positive_env("FRAMELESS_AUTH_LOGIN_WINDOW_SECONDS", 600)
AUTH_REGISTER_WINDOW_SECONDS = positive_env("FRAMELESS_AUTH_REGISTER_WINDOW_SECONDS", 3600)
# Only the Vercel runtime may attest its canonical IP header. Never trust arbitrary XFF.
AUTH_TRUST_VERCEL_PROXY = IS_VERCEL

# Mail credentials are server-only. Never fall back to printing real codes.
EMAIL_BACKEND = "django.core.mail.backends.smtp.EmailBackend"
EMAIL_HOST = "smtp.gmail.com"
EMAIL_PORT = 587
EMAIL_USE_TLS = True
EMAIL_TIMEOUT = 5
EMAIL_HOST_USER = os.getenv("FRAMELESS_EMAIL_USER", "frameless.team05@gmail.com")
EMAIL_HOST_PASSWORD = os.getenv("FRAMELESS_EMAIL_PASSWORD", "")
DEFAULT_FROM_EMAIL = f"FrameLESS <{EMAIL_HOST_USER}>"
AUTH_EMAIL_ENABLED = bool(EMAIL_HOST_USER and EMAIL_HOST_PASSWORD)
AUTH_GOOGLE_CLIENT_ID = os.getenv("FRAMELESS_GOOGLE_CLIENT_ID", "").strip()
AUTH_KAKAO_CLIENT_ID = os.getenv("FRAMELESS_KAKAO_NATIVE_KEY", "").strip()

SECURE_CONTENT_TYPE_NOSNIFF = True
SECURE_SSL_REDIRECT = IS_HOSTED
SECURE_HSTS_SECONDS = 3600 if IS_HOSTED else 0
SESSION_COOKIE_SECURE = IS_HOSTED
CSRF_COOKIE_SECURE = IS_HOSTED
if IS_HOSTED:
    SECURE_PROXY_SSL_HEADER = ("HTTP_X_FORWARDED_PROTO", "https")

LOGGING = {
    "version": 1,
    "disable_existing_loggers": False,
    "formatters": {
        "analysis": {"format": "%(levelname)s %(name)s %(message)s"},
    },
    "handlers": {
        "analysis_console": {
            "class": "logging.StreamHandler",
            "formatter": "analysis",
        },
    },
    "loggers": {
        "server.analysis": {
            "handlers": ["analysis_console"],
            "level": "INFO",
            "propagate": False,
        },
        "server.views": {
            "handlers": ["analysis_console"],
            "level": "INFO",
            "propagate": False,
        },
    },
}
