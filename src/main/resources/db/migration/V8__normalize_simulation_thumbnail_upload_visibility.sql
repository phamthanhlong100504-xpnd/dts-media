-- V6 retained existing policies. Align legacy thumbnail policies with private uploads.
UPDATE public.upload_policies
SET visibility = 'PRIVATE', updated_at = CURRENT_TIMESTAMP
WHERE target_type = 'SIMULATION_THUMBNAIL'
  AND deleted_at IS NULL
  AND visibility = 'PUBLIC';
