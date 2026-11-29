from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("server", "0018_article_images")]
    operations = [migrations.AddField(
        model_name="article", name="body_formatting",
        field=models.JSONField(null=True, blank=True),
    )]
