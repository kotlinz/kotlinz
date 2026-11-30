require 'fileutils'
require 'open3'
require 'tmpdir'

root = File.expand_path('../..', __dir__)
properties = 'gradle/wrapper/gradle-wrapper.properties'

def run_wrapper(directory)
  env = { 'GRADLE_USER_HOME' => File.join(directory, 'cache') }
  Open3.capture2e(env, File.join(directory, 'gradlew'), '--version', chdir: directory)
end

Dir.mktmpdir('gradle-wrapper-checksum-', root) do |directory|
  FileUtils.mkdir_p(File.join(directory, 'gradle/wrapper'))
  %w[gradlew gradle/wrapper/gradle-wrapper.jar].each do |path|
    FileUtils.cp(File.join(root, path), File.join(directory, path))
  end

  config = File.read(File.join(root, properties))
  abort 'Missing pinned Gradle distribution checksum.' unless config.match?(/^distributionSha256Sum=[0-9a-f]{64}$/)

  File.write(File.join(directory, properties), config)
  output, status = run_wrapper(directory)
  abort output unless status.success?

  File.rename(File.join(directory, 'cache'), File.join(directory, 'verified-cache'))
  incorrect_config = config.sub(/^distributionSha256Sum=.*/, "distributionSha256Sum=#{'0' * 64}")
  File.write(File.join(directory, properties), incorrect_config)
  output, status = run_wrapper(directory)
  abort output unless !status.success? && output.include?('Verification of Gradle distribution failed')
end
